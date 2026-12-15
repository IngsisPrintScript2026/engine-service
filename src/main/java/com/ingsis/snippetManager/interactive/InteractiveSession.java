package com.ingsis.snippetManager.interactive;

import com.ingsis.snippetManager.engine.language.SupportedLanguage;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record InteractiveSession(
        String id,
        String owner,
        UUID snippetId,
        SupportedLanguage language,
        String version,
        Map<String, String> envs,
        InteractiveStatus status,
        List<String> scriptedInputs) {

    public InteractiveSession(
            String id,
            String owner,
            UUID snippetId,
            SupportedLanguage language,
            String version,
            Map<String, String> envs,
            InteractiveStatus status) {
        this(id, owner, snippetId, language, version, envs, status, null);
    }

    public boolean scripted() {
        return scriptedInputs != null;
    }
}
