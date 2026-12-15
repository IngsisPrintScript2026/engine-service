package com.ingsis.snippetManager.dto.response;

import com.ingsis.snippetManager.engine.language.SupportedLanguage;
import java.util.List;

public record LanguageDTO(
        SupportedLanguage language,
        String name,
        String extension,
        List<String> versions,
        String defaultVersion) {}
