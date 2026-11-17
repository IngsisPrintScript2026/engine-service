package com.ingsis.snippetManager.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ingsis.snippetManager.engine.dto.request.FormatRequestDTO;
import com.ingsis.snippetManager.engine.dto.request.RunSnippetRequestDTO;
import com.ingsis.snippetManager.engine.dto.request.TestRequestDTO;
import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import com.ingsis.snippetManager.engine.supportedRules.FormatterSupportedRules;
import com.ingsis.snippetManager.engine.supportedRules.LintSupportedRules;
import com.ingsis.snippetManager.intermediate.azureStorageConfig.AssetService;
import com.ingsis.snippetManager.redis.dto.testing.SnippetTestStatus;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

/** Runs PrintScript on the code kept in the asset service (US #1, #9, #12-#16). */
class SnippetRunnerServiceTest {

    private static final SupportedLanguage PS = SupportedLanguage.PRINTSCRIPT;
    private final AssetService assets = mock(AssetService.class);
    private final SnippetRunnerService service =
            new SnippetRunnerService(assets, new LanguageEngineFactory());
    private final UUID id = UUID.randomUUID();
    private final UUID missing = UUID.randomUUID();

    private void code(String content) {
        when(assets.getSnippet(id)).thenReturn(ResponseEntity.ok(content));
        when(assets.getSnippet(missing)).thenReturn(ResponseEntity.notFound().build());
    }

    @Test
    void executesTheStoredSnippet() {
        code("println(\"hola\");");
        assertEquals(
                List.of("hola"),
                service.execute(new RunSnippetRequestDTO(id, PS, List.of(), "1.0", Map.of()))
                        .outputs());
        assertFalse(
                service.execute(new RunSnippetRequestDTO(missing, PS, List.of(), "1.0", Map.of()))
                        .errors()
                        .isEmpty());
    }

    @Test
    void formatFailsForAMissingOrBrokenSnippet() {
        code("println(\"sin cerrar");
        FormatterSupportedRules none = new FormatterSupportedRules(Map.of());
        assertFalse(service.format(new FormatRequestDTO(missing, id, "1.0", PS, none)).isCorrect());
        assertFalse(service.format(new FormatRequestDTO(id, id, "1.0", PS, none)).isCorrect());
    }

    @Test
    void lintsAndValidates() {
        code("let my_var: number = 1;");
        LintSupportedRules camel =
                new LintSupportedRules(Map.of("identifier_format", "camel case"));
        assertFalse(service.analyze(id, "1.0", camel, PS).isCorrect());
        assertFalse(service.analyze(missing, "1.0", camel, PS).isCorrect());
        assertTrue(service.validate(id, PS, "1.0").isCorrect());
        assertFalse(service.validate(missing, PS, "1.0").isCorrect());

        code("let x: number = ;");
        assertFalse(service.validate(id, PS, "1.0").isCorrect());
    }

    @Test
    void comparesTheOutputsOfATest() {
        code("println(\"hola\");");
        assertEquals(SnippetTestStatus.PASSED, test(List.of("hola")));
        assertEquals(SnippetTestStatus.FAILED, test(List.of("chau")));

        code("println(sinDeclarar);");
        assertEquals(SnippetTestStatus.FAILED, test(List.of()));

        when(assets.getSnippet(id)).thenThrow(new IllegalStateException("asset caído"));
        assertEquals(SnippetTestStatus.FAILED, test(List.of()));
    }

    @Test
    void aFailedSaveIsReported() {
        code("let a:number=1;");
        when(assets.saveSnippet(any(), anyString())).thenThrow(new IllegalStateException("x"));
        assertFalse(
                service.format(
                                new FormatRequestDTO(
                                        id,
                                        UUID.randomUUID(),
                                        "1.0",
                                        PS,
                                        new FormatterSupportedRules(Map.of())))
                        .isCorrect());
    }

    private SnippetTestStatus test(List<String> expected) {
        return service.test(new TestRequestDTO(id, List.of(), expected, PS, "1.0", Map.of()))
                .status();
    }
}
