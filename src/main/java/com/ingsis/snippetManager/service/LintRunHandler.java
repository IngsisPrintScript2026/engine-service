package com.ingsis.snippetManager.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.dto.event.lint.LintRequestEvent;
import com.ingsis.snippetManager.dto.event.lint.LintResultEvent;
import com.ingsis.snippetManager.dto.event.lint.LintStatus;
import com.ingsis.snippetManager.engine.Results;
import com.ingsis.snippetManager.messaging.producer.LintResultProducer;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import result.Result;

@Component
public class LintRunHandler {

    private static final Logger logger = LoggerFactory.getLogger(LintRunHandler.class);

    private final SnippetRunnerService service;
    private final LintResultProducer producer;
    private final ObjectMapper objectMapper;

    public LintRunHandler(
            SnippetRunnerService service, LintResultProducer producer, ObjectMapper objectMapper) {
        this.service = service;
        this.producer = producer;
        this.objectMapper = objectMapper;
    }

    public void run(String payload) throws Exception {
        producer.emit(result(payload));
    }

    String result(String payload) throws Exception {
        LintRequestEvent event = objectMapper.readValue(payload, LintRequestEvent.class);
        logger.info("[LINT] Processing Snippet({})", event.snippetId());
        Result<String> response =
                service.analyze(
                        event.snippetId(),
                        event.version(),
                        event.supportedRules(),
                        event.language());
        return objectMapper.writeValueAsString(
                new LintResultEvent(
                        event.eventId(),
                        event.ownerId(),
                        event.snippetId(),
                        response.isCorrect() ? LintStatus.PASSED : LintStatus.FAILED,
                        violationsOf(response)));
    }

    static List<String> violationsOf(Result<String> response) {
        String error = Results.errorOrNull(response);
        if (error == null || error.isBlank()) {
            return List.of();
        }
        return error.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
    }
}
