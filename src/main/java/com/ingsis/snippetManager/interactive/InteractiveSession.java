package com.ingsis.snippetManager.interactive;

import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import java.util.List;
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
        InteractiveStatus status,
        List<String> scriptedInputs) {

    /** An interactive session: the inputs come from the user. */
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

    public InteractiveSession withStatus(InteractiveStatus newStatus) {
        return new InteractiveSession(
                id, owner, snippetId, language, version, envs, newStatus, scriptedInputs);
    }

    /** A test run (US #9): readInput is answered with these inputs, without waiting. */
    public boolean scripted() {
        return scriptedInputs != null;
    }
}
