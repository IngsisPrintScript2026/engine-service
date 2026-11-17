package com.ingsis.snippetManager.interactive;

import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import java.util.Map;
import java.util.UUID;

/** Everything needed to (re)run the execution: if the engine goes down it is replayed from here. */
public record InteractiveSession(
        String id,
        String owner,
        UUID snippetId,
        SupportedLanguage language,
        String version,
        Map<String, String> envs,
        InteractiveStatus status) {}
