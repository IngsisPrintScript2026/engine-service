package com.ingsis.snippetManager.interactive.dto;

import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * inputs: null for an interactive run (each readInput waits for the user, US #10). A list runs a
 * test (US #9): readInput answers with those values in order, without waiting, and with "" once
 * they run out (the same as POST /run/test), while outputs are still streamed as events.
 */
public record StartInteractiveRequest(
        UUID snippetId,
        SupportedLanguage language,
        String version,
        Map<String, String> envs,
        List<String> inputs) {

    public StartInteractiveRequest(
            UUID snippetId, SupportedLanguage language, String version, Map<String, String> envs) {
        this(snippetId, language, version, envs, null);
    }
}
