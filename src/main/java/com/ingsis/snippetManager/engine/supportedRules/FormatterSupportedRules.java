package com.ingsis.snippetManager.engine.supportedRules;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The active formatter rules of a user, keyed with PrintScript's own config keys (e.g.
 * "enforce-spacing-around-equals"). Serialized as that plain JSON object, so the engine hands it to
 * PrintScript untouched and new rules need no code here. Unknown keys (e.g. from an older message)
 * are ignored by PrintScript.
 */
public record FormatterSupportedRules(Map<String, Object> config) {

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public FormatterSupportedRules {
        config =
                config == null
                        ? Map.of()
                        : Collections.unmodifiableMap(new LinkedHashMap<>(config));
    }

    @JsonValue
    @Override
    public Map<String, Object> config() {
        return config;
    }
}
