package com.ingsis.snippetManager.dto.event.format;

import com.ingsis.snippetManager.engine.language.SupportedLanguage;
import com.ingsis.snippetManager.engine.rules.FormatterSupportedRules;
import java.util.UUID;

public record FormatRequestEvent(
        UUID eventId,
        String ownerId,
        UUID snippetId,
        UUID formatId,
        SupportedLanguage language,
        String version,
        FormatterSupportedRules rules) {}
