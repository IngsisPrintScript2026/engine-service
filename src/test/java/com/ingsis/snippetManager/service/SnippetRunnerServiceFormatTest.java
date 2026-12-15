package com.ingsis.snippetManager.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ingsis.snippetManager.client.AssetService;
import com.ingsis.snippetManager.dto.request.FormatRequestDTO;
import com.ingsis.snippetManager.engine.LanguageEngineFactory;
import com.ingsis.snippetManager.engine.language.SupportedLanguage;
import com.ingsis.snippetManager.engine.rules.FormatterSupportedRules;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

/**
 * US #12 and #13: formatting writes the formatted copy to its own slot and never overwrites the
 * original snippet.
 */
class SnippetRunnerServiceFormatTest {

    @Test
    void formatSavesToTheFormatSlotAndKeepsTheOriginal() {
        AssetService assets = mock(AssetService.class);
        UUID snippetId = UUID.randomUUID();
        UUID formatId = UUID.randomUUID();
        when(assets.getSnippet(snippetId)).thenReturn(ResponseEntity.ok("let a:number=1;"));
        when(assets.saveSnippet(any(), anyString())).thenReturn(ResponseEntity.ok(formatId));
        SnippetRunnerService service =
                new SnippetRunnerService(assets, new LanguageEngineFactory());

        var result =
                service.format(
                        new FormatRequestDTO(
                                snippetId,
                                formatId,
                                "1.0",
                                SupportedLanguage.PRINTSCRIPT,
                                new FormatterSupportedRules(
                                        Map.of("enforce-spacing-around-equals", true))));

        assertTrue(result.isCorrect());
        verify(assets).saveSnippet(eq(formatId), anyString());
        verify(assets, never()).saveSnippet(eq(snippetId), anyString());
    }
}
