package com.ingsis.snippetManager.interactive.dto;

import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import java.util.Map;
import java.util.UUID;

public record StartInteractiveRequest(
        UUID snippetId, SupportedLanguage language, String version, Map<String, String> envs) {}
