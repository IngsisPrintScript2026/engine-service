package com.ingsis.snippetManager.redis.dto.format;

import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import com.ingsis.snippetManager.engine.supportedRules.FormatterSupportedRules;
import java.util.UUID;

/** eventId: id of the request in the snippet service outbox (null if sent by an older version). */
public record FormatRequestEvent(
        UUID eventId,
        String ownerId,
        UUID snippetId,
        UUID formatId,
        SupportedLanguage language,
        String version,
        FormatterSupportedRules rules) {}
