package com.ingsis.snippetManager.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ingsis.snippetManager.engine.dto.request.FormatRequestDTO;
import com.ingsis.snippetManager.engine.dto.request.LintRequestDTO;
import com.ingsis.snippetManager.engine.dto.request.RunSnippetRequestDTO;
import com.ingsis.snippetManager.engine.dto.request.SimpleRunSnippet;
import com.ingsis.snippetManager.engine.dto.request.TestRequestDTO;
import com.ingsis.snippetManager.engine.dto.response.RunSnippetResponseDTO;
import com.ingsis.snippetManager.engine.dto.response.TestResponseDTO;
import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import com.ingsis.snippetManager.engine.supportedRules.FormatterSupportedRules;
import com.ingsis.snippetManager.engine.supportedRules.LintSupportedRules;
import com.ingsis.snippetManager.interactive.InteractiveController;
import com.ingsis.snippetManager.interactive.InteractiveExecutionService;
import com.ingsis.snippetManager.interactive.dto.InteractiveEventsResponse;
import com.ingsis.snippetManager.interactive.dto.InteractiveInputRequest;
import com.ingsis.snippetManager.interactive.dto.StartInteractiveRequest;
import com.ingsis.snippetManager.redis.dto.testing.SnippetTestStatus;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import result.Result;

/** The engine's HTTP endpoints delegate to its services and translate their results. */
class ControllersTest {

    private static final SupportedLanguage PS = SupportedLanguage.PRINTSCRIPT;
    private final SnippetRunnerService runner = mock(SnippetRunnerService.class);
    private final RunController run = new RunController(runner);
    private final UUID id = UUID.randomUUID();
    private final Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject("ana").build();

    @Test
    void runEndpoints() {
        RunSnippetRequestDTO exec = new RunSnippetRequestDTO(id, PS, List.of(), "1.0", Map.of());
        when(runner.execute(exec)).thenReturn(new RunSnippetResponseDTO(List.of("1"), List.of()));
        assertEquals(List.of("1"), run.execute(jwt, exec).outputs());

        FormatRequestDTO format =
                new FormatRequestDTO(id, id, "1.0", PS, new FormatterSupportedRules(Map.of()));
        when(runner.format(format)).thenReturn(Result.success(id));
        assertEquals(id, run.format(jwt, format));

        when(runner.analyze(any(), any(), any(), any())).thenReturn(Result.failure("my_var"));
        assertFalse(
                run.analyze(
                                jwt,
                                new LintRequestDTO(id, PS, "1.0", new LintSupportedRules(Map.of())))
                        .valid());

        when(runner.validate(id, PS, "1.0")).thenReturn(Result.success("ok"));
        assertTrue(run.validate(jwt, new SimpleRunSnippet(id, PS, "1.0")).valid());

        TestRequestDTO test = new TestRequestDTO(id, List.of(), List.of(), PS, "1.0", Map.of());
        when(runner.test(test))
                .thenReturn(new TestResponseDTO(List.of(), List.of(), SnippetTestStatus.PASSED));
        assertEquals(SnippetTestStatus.PASSED, run.test(jwt, test).getBody().status());
    }

    @Test
    void interactiveEndpoints() {
        InteractiveExecutionService service = mock(InteractiveExecutionService.class);
        InteractiveController controller = new InteractiveController(service);
        StartInteractiveRequest start = new StartInteractiveRequest(id, PS, "1.1", Map.of());
        when(service.start("ana", start)).thenReturn("s1");
        assertEquals("s1", controller.start(jwt, start).sessionId());

        InteractiveEventsResponse events = new InteractiveEventsResponse(List.of(), 0, false);
        when(service.events(eq("ana"), eq("s1"), eq(0L), any(Duration.class))).thenReturn(events);
        assertEquals(events, controller.events(jwt, "s1", 0, 999_999));
        verify(service).events("ana", "s1", 0, Duration.ofMillis(20_000));

        controller.input(jwt, "s1", new InteractiveInputRequest("Ana", 0L));
        controller.input(jwt, "s1", null);
        verify(service).sendInput("ana", "s1", "Ana", 0L);
        verify(service).sendInput("ana", "s1", "", null);
    }

    @Test
    void onlyPrintScriptIsSupported() {
        LanguageEngineFactory factory = new LanguageEngineFactory();
        assertThrows(IllegalArgumentException.class, () -> factory.getEngine(null));
        assertThrows(
                IllegalArgumentException.class,
                () -> factory.getEngine(SupportedLanguage.JAVASCRIPT));
    }
}
