package com.ingsis.snippetManager.engine.printscript;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.engine.supportedRules.FormatterSupportedRules;
import com.ingsis.snippetManager.engine.supportedRules.LintSupportedRules;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Map;

/**
 * Writes the user's active rules as the config file PrintScript's FormatService
 * / LintService read (YamlFormatRulesLoader / YamlScaRulesLoader). The rules
 * already use PrintScript's keys, and JSON is valid YAML, so they are
 * serialized as they come.
 */
final class PrintScriptRules {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private PrintScriptRules() {
    }

    static InputStream formatConfig(FormatterSupportedRules rules) {
        return rules == null ? null : toStream(rules.config());
    }

    static InputStream lintConfig(LintSupportedRules rules) {
        return rules == null ? null : toStream(rules.config());
    }

    private static InputStream toStream(Map<String, Object> config) {
        try {
            return new ByteArrayInputStream(MAPPER.writeValueAsBytes(config));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize PrintScript rules", e);
        }
    }
}
