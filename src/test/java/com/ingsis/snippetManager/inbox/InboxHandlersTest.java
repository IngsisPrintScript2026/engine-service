package com.ingsis.snippetManager.inbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.engine.SnippetRunnerService;
import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import com.ingsis.snippetManager.engine.supportedRules.FormatterSupportedRules;
import com.ingsis.snippetManager.engine.supportedRules.LintSupportedRules;
import com.ingsis.snippetManager.redis.dto.format.FormatRequestEvent;
import com.ingsis.snippetManager.redis.dto.format.FormatResultEvent;
import com.ingsis.snippetManager.redis.dto.format.FormatStatus;
import com.ingsis.snippetManager.redis.dto.lint.LintRequestEvent;
import com.ingsis.snippetManager.redis.dto.lint.LintResultEvent;
import com.ingsis.snippetManager.redis.dto.lint.LintStatus;
import com.ingsis.snippetManager.redis.resultProducer.FormatResultProducer;
import com.ingsis.snippetManager.redis.resultProducer.LintResultProducer;
import com.ingsis.snippetManager.status.SnippetStatusService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import result.Result;

/** US #12 and #15: each inbox request is run, its status recorded and its result built. */
class InboxHandlersTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final SnippetRunnerService runner = mock(SnippetRunnerService.class);
    private final SnippetStatusService status = mock(SnippetStatusService.class);
    private final UUID snippet = UUID.randomUUID();
    private final UUID eventId = UUID.randomUUID();

    private final FormatResultProducer formatProducer = mock(FormatResultProducer.class);
    private final FormatInboxHandler format =
            new FormatInboxHandler(runner, formatProducer, status, mapper);
    private final LintResultProducer lintProducer = mock(LintResultProducer.class);
    private final LintInboxHandler lint =
            new LintInboxHandler(runner, lintProducer, status, mapper);

    private String formatRequest() throws Exception {
        return mapper.writeValueAsString(
                new FormatRequestEvent(
                        eventId,
                        "ana",
                        snippet,
                        UUID.randomUUID(),
                        SupportedLanguage.PRINTSCRIPT,
                        "1.0",
                        new FormatterSupportedRules(Map.of())));
    }

    private String lintRequest() throws Exception {
        return mapper.writeValueAsString(
                new LintRequestEvent(
                        eventId,
                        "ana",
                        snippet,
                        SupportedLanguage.PRINTSCRIPT,
                        new LintSupportedRules(Map.of("identifier_format", "camel case")),
                        "1.0"));
    }

    @Test
    void formatsAndReportsTheResult() throws Exception {
        when(runner.format(any())).thenReturn(Result.success(UUID.randomUUID()));
        FormatResultEvent ok =
                mapper.readValue(format.handle(formatRequest()), FormatResultEvent.class);
        assertEquals(FormatStatus.PASSED, ok.status());
        verify(status).markFormatted(snippet);

        when(runner.format(any())).thenReturn(Result.failure("roto"));
        FormatResultEvent bad =
                mapper.readValue(format.handle(formatRequest()), FormatResultEvent.class);
        assertEquals(FormatStatus.FAILED, bad.status());

        FormatResultEvent gaveUp =
                mapper.readValue(
                        format.failure(formatRequest(), "gave up"), FormatResultEvent.class);
        assertEquals(FormatStatus.FAILED, gaveUp.status());
        assertEquals(InboxType.FORMAT, format.type());
        format.publish("{}");
        verify(formatProducer).emit("{}");
    }

    @Test
    void lintsAndReportsTheViolations() throws Exception {
        when(runner.analyze(any(), any(), any(), any())).thenReturn(Result.success("ok"));
        LintResultEvent ok = mapper.readValue(lint.handle(lintRequest()), LintResultEvent.class);
        assertEquals(LintStatus.PASSED, ok.status());
        verify(status).markLinted(snippet);

        when(runner.analyze(any(), any(), any(), any()))
                .thenReturn(Result.failure("my_var no es camel case\nother_var tampoco"));
        LintResultEvent bad = mapper.readValue(lint.handle(lintRequest()), LintResultEvent.class);
        assertEquals(LintStatus.FAILED, bad.status());
        assertEquals(2, bad.violations().size());

        LintResultEvent gaveUp =
                mapper.readValue(lint.failure(lintRequest(), "gave up"), LintResultEvent.class);
        assertEquals(List.of("gave up"), gaveUp.violations());
        assertEquals(InboxType.LINT, lint.type());
        lint.publish("{}");
        verify(lintProducer).emit("{}");
    }
}
