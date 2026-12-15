package com.ingsis.snippetManager.dto.request;

import com.ingsis.snippetManager.engine.language.SupportedLanguage;
import com.ingsis.snippetManager.engine.rules.FormatterSupportedRules;
import java.util.UUID;

public record FormatRequestDTO(
        UUID snippetId,
        UUID formatId,
        String version,
        SupportedLanguage language,
        FormatterSupportedRules formatterSupportedRules) {}
