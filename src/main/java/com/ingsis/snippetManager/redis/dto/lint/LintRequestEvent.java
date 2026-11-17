package com.ingsis.snippetManager.redis.dto.lint;

import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import com.ingsis.snippetManager.engine.supportedRules.LintSupportedRules;
import java.util.UUID;

/** eventId: id of the request in the snippet service outbox (null if sent by an older version). */
public record LintRequestEvent(
        UUID eventId,
        String ownerId,
        UUID snippetId,
        SupportedLanguage language,
        LintSupportedRules supportedRules,
        String version) {}
