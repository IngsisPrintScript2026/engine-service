package com.ingsis.snippetManager.dto.event.lint;

import com.ingsis.snippetManager.engine.language.SupportedLanguage;
import com.ingsis.snippetManager.engine.rules.LintSupportedRules;
import java.util.UUID;

/** eventId: id of the request in the snippet service outbox (null if sent by an older version). */
public record LintRequestEvent(
        UUID eventId,
        String ownerId,
        UUID snippetId,
        SupportedLanguage language,
        LintSupportedRules supportedRules,
        String version) {}
