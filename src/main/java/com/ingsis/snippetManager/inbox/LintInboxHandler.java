package com.ingsis.snippetManager.inbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.engine.SnippetRunnerService;
import com.ingsis.snippetManager.redis.dto.lint.LintRequestEvent;
import com.ingsis.snippetManager.redis.dto.lint.LintResultEvent;
import com.ingsis.snippetManager.redis.dto.lint.LintStatus;
import com.ingsis.snippetManager.redis.requestConsumer.LintRequestConsumer;
import com.ingsis.snippetManager.redis.resultProducer.LintResultProducer;
import com.ingsis.snippetManager.status.SnippetStatusService;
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
    private final SnippetStatusService statusService;
    private final ObjectMapper objectMapper;

    public LintInboxHandler(SnippetRunnerService service, LintResultProducer producer,
            SnippetStatusService statusService, ObjectMapper objectMapper) {
        this.service = service;
        this.producer = producer;
        this.statusService = statusService;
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
        statusService.markLintPending(event.snippetId());
        Result<String> response = service.analyze(event.snippetId(), event.version(), event.supportedRules(),
                event.language());
        if (response.isCorrect()) {
            statusService.markLinted(event.snippetId());
        } else {
            statusService.markLintFailed(event.snippetId(), "LINT_ERRORS");
        }
        LintStatus status = response.isCorrect() ? LintStatus.PASSED : LintStatus.FAILED;
        return objectMapper.writeValueAsString(new LintResultEvent(event.eventId(), event.ownerId(), event.snippetId(),
                status, LintRequestConsumer.violationsOf(response)));
    }

    @Override
    public String failure(String payload, String reason) throws Exception {
        LintRequestEvent event = objectMapper.readValue(payload, LintRequestEvent.class);
        statusService.markLintFailed(event.snippetId(), reason);
        return objectMapper.writeValueAsString(new LintResultEvent(event.eventId(), event.ownerId(), event.snippetId(),
                LintStatus.FAILED, List.of(reason)));
    }

    @Override
    public void publish(String result) {
        producer.emit(result);
    }
}
