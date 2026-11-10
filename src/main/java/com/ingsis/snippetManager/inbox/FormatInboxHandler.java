package com.ingsis.snippetManager.inbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.engine.SnippetRunnerService;
import com.ingsis.snippetManager.redis.dto.format.FormatRequestEvent;
import com.ingsis.snippetManager.redis.dto.format.FormatResultEvent;
import com.ingsis.snippetManager.redis.dto.format.FormatStatus;
import com.ingsis.snippetManager.redis.resultProducer.FormatResultProducer;
import com.ingsis.snippetManager.status.SnippetStatusService;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import result.Result;

/** Formats the snippet of a request with the owner's rules (US #12). */
@Component
public class FormatInboxHandler implements InboxHandler {

    private static final Logger logger = LoggerFactory.getLogger(FormatInboxHandler.class);

    private final SnippetRunnerService service;
    private final FormatResultProducer producer;
    private final SnippetStatusService statusService;
    private final ObjectMapper objectMapper;

    public FormatInboxHandler(SnippetRunnerService service, FormatResultProducer producer,
            SnippetStatusService statusService, ObjectMapper objectMapper) {
        this.service = service;
        this.producer = producer;
        this.statusService = statusService;
        this.objectMapper = objectMapper;
    }

    @Override
    public InboxType type() {
        return InboxType.FORMAT;
    }

    @Override
    public String handle(String payload) throws Exception {
        FormatRequestEvent event = objectMapper.readValue(payload, FormatRequestEvent.class);
        logger.info("[FORMAT] Processing Snippet({})", event.snippetId());
        statusService.markFormatPending(event.snippetId());
        Result<UUID> formatted = service.format(event.snippetId(), event.formatId(), event.version(), event.rules(),
                event.language());
        FormatStatus status;
        if (formatted.isCorrect()) {
            statusService.markFormatted(event.snippetId());
            status = FormatStatus.PASSED;
        } else {
            statusService.markFormatFailed(event.snippetId(), "FORMAT_ERROR");
            status = FormatStatus.FAILED;
        }
        return objectMapper
                .writeValueAsString(new FormatResultEvent(event.eventId(), event.ownerId(), event.snippetId(), status));
    }

    @Override
    public String failure(String payload, String reason) throws Exception {
        FormatRequestEvent event = objectMapper.readValue(payload, FormatRequestEvent.class);
        statusService.markFormatFailed(event.snippetId(), reason);
        return objectMapper.writeValueAsString(
                new FormatResultEvent(event.eventId(), event.ownerId(), event.snippetId(), FormatStatus.FAILED));
    }

    @Override
    public void publish(String result) {
        producer.emit(result);
    }
}
