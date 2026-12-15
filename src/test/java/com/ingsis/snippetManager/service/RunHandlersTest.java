package com.ingsis.snippetManager.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.dto.event.format.FormatRequestEvent;
import com.ingsis.snippetManager.dto.event.format.FormatResultEvent;
import com.ingsis.snippetManager.dto.event.format.FormatStatus;
import com.ingsis.snippetManager.dto.event.lint.LintRequestEvent;
import com.ingsis.snippetManager.dto.event.lint.LintResultEvent;
import com.ingsis.snippetManager.dto.event.lint.LintStatus;
import com.ingsis.snippetManager.engine.language.SupportedLanguage;
import com.ingsis.snippetManager.engine.rules.FormatterSupportedRules;
import com.ingsis.snippetManager.engine.rules.LintSupportedRules;
import com.ingsis.snippetManager.messaging.producer.FormatResultProducer;
import com.ingsis.snippetManager.messaging.producer.LintResultProducer;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import result.Result;

class RunHandlersTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final SnippetRunnerService runner = mock(SnippetRunnerService.class);
    private final UUID snippet = UUID.randomUUID();
    private final UUID eventId = UUID.randomUUID();

    private final FormatResultProducer formatProducer = mock(FormatResultProducer.class);
    private final FormatRunHandler format = new FormatRunHandler(runner, formatProducer, mapper);
    private final LintResultProducer lintProducer = mock(LintResultProducer.class);
    private final LintRunHandler lint = new LintRunHandler(runner, lintProducer, mapper);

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
                mapper.readValue(format.result(formatRequest()), FormatResultEvent.class);
        assertEquals(FormatStatus.PASSED, ok.status());
        assertEquals(eventId, ok.eventId());

        when(runner.format(any())).thenReturn(Result.failure("roto"));
        FormatResultEvent bad =
                mapper.readValue(format.result(formatRequest()), FormatResultEvent.class);
        assertEquals(FormatStatus.FAILED, bad.status());

        format.run(formatRequest());
        verify(formatProducer).emit(anyString());
    }

    @Test
    void lintsAndReportsTheViolations() throws Exception {
        when(runner.analyze(any(), any(), any(), any())).thenReturn(Result.success("ok"));
        LintResultEvent ok = mapper.readValue(lint.result(lintRequest()), LintResultEvent.class);
        assertEquals(LintStatus.PASSED, ok.status());
        assertEquals(eventId, ok.eventId());

        when(runner.analyze(any(), any(), any(), any()))
                .thenReturn(Result.failure("my_var no es camel case\nother_var tampoco"));
        LintResultEvent bad = mapper.readValue(lint.result(lintRequest()), LintResultEvent.class);
        assertEquals(LintStatus.FAILED, bad.status());
        assertEquals(2, bad.violations().size());

        lint.run(lintRequest());
        verify(lintProducer).emit(anyString());
    }
}
