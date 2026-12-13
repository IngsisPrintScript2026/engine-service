package com.ingsis.snippetManager.engine.dto.response;

import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import java.util.List;

/** A language the platform can run (GET /languages): the UI offers these and their versions. */
public record LanguageDTO(
        SupportedLanguage language,
        String name,
        String extension,
        List<String> versions,
        String defaultVersion) {}
