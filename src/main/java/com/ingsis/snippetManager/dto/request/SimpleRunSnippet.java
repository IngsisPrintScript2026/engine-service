package com.ingsis.snippetManager.dto.request;

import com.ingsis.snippetManager.engine.language.SupportedLanguage;
import java.util.UUID;

public record SimpleRunSnippet(UUID snippetId, SupportedLanguage language, String version) {}
