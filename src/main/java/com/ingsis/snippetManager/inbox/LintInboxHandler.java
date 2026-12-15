package com.ingsis.snippetManager.inbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.dto.event.lint.LintRequestEvent;
import com.ingsis.snippetManager.dto.event.lint.LintResultEvent;
import com.ingsis.snippetManager.dto.event.lint.LintStatus;
import com.ingsis.snippetManager.engine.Results;
import com.ingsis.snippetManager.messaging.producer.LintResultProducer;
import com.ingsis.snippetManager.service.SnippetRunnerService;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import result.Result;

/** Lints the snippet of a request with the owner's rules (US #15). */
@Component
public class LintInboxHandler implements InboxHandler {

    private static final Logger logger = LoggerFactory.getLogger(LintInboxHandler.class);

    private final SnippetRunnerService service;
    private final LintResultProducer producer;
    private final ObjectMapper objectMapper;

    public LintInboxHandler(
            SnippetRunnerService service, LintResultProducer producer, ObjectMapper objectMapper) {
        this.service = service;
        this.producer = producer;
        this.objectMapper = objectMapper;
    }

    @Override
    public InboxType type() {
        return InboxType.LINT;
    }

    @Override
    public String handle(String payload) throws Exception {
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

    /** One message per broken lint rule: the lines of the error (empty when it passed). */
    static List<String> violationsOf(Result<String> response) {
        String error = Results.errorOrNull(response);
        if (error == null || error.isBlank()) {
            return List.of();
        }
        return error.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
    }

    @Override
    public String failure(String payload, String reason) throws Exception {
        LintRequestEvent event = objectMapper.readValue(payload, LintRequestEvent.class);
        return objectMapper.writeValueAsString(
                new LintResultEvent(
                        event.eventId(),
                        event.ownerId(),
                        event.snippetId(),
                        LintStatus.FAILED,
                        List.of(reason)));
    }

    @Override
    public void publish(String result) {
        producer.emit(result);
    }
}
