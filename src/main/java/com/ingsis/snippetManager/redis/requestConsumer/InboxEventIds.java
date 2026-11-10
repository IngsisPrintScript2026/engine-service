package com.ingsis.snippetManager.redis.requestConsumer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.connection.stream.ObjectRecord;

/** Identity of a request for the inbox. */
final class InboxEventIds {

    private InboxEventIds() {
    }

    /**
     * The eventId of the outbox row. A message without it (older snippet service or
     * unreadable body) falls back to the id of the stream record.
     */
    static String of(ObjectMapper objectMapper, ObjectRecord<String, String> record) {
        try {
            JsonNode eventId = objectMapper.readTree(record.getValue()).get("eventId");
            if (eventId != null && !eventId.isNull() && !eventId.asText().isBlank()) {
                return eventId.asText();
            }
        } catch (Exception ignored) {
            // falls back to the record id
        }
        return "record-" + record.getId().getValue();
    }
}
