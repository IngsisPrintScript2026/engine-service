package com.ingsis.snippetManager.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.dto.event.format.FormatRequestEvent;
import com.ingsis.snippetManager.dto.event.format.FormatResultEvent;
import com.ingsis.snippetManager.dto.event.format.FormatStatus;
import com.ingsis.snippetManager.dto.request.FormatRequestDTO;
import com.ingsis.snippetManager.messaging.producer.FormatResultProducer;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import result.Result;

@Component
public class FormatRunHandler {

    private static final Logger logger = LoggerFactory.getLogger(FormatRunHandler.class);

    private final SnippetRunnerService service;
    private final FormatResultProducer producer;
    private final ObjectMapper objectMapper;

    public FormatRunHandler(
            SnippetRunnerService service,
            FormatResultProducer producer,
            ObjectMapper objectMapper) {
        this.service = service;
        this.producer = producer;
        this.objectMapper = objectMapper;
    }

    public void run(String payload) throws Exception {
        producer.emit(result(payload));
    }

    String result(String payload) throws Exception {
        FormatRequestEvent event = objectMapper.readValue(payload, FormatRequestEvent.class);
        logger.info("[FORMAT] Processing Snippet({})", event.snippetId());
        Result<UUID> formatted =
                service.format(
                        new FormatRequestDTO(
                                event.snippetId(),
                                event.formatId(),
                                event.version(),
                                event.language(),
                                event.rules()));
        return objectMapper.writeValueAsString(
                new FormatResultEvent(
                        event.eventId(),
                        event.ownerId(),
                        event.snippetId(),
                        formatted.isCorrect() ? FormatStatus.PASSED : FormatStatus.FAILED));
    }
}
