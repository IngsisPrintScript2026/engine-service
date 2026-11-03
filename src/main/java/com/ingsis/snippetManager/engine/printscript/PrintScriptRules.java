package com.ingsis.snippetManager.engine.printscript;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ingsis.snippetManager.engine.supportedRules.FormatterSupportedRules;
import com.ingsis.snippetManager.engine.supportedRules.LintSupportedRules;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Translates the platform rules into the config file PrintScript's
 * FormatService / LintService read (YamlFormatRulesLoader /
 * YamlScaRulesLoader). JSON is valid YAML, so we serialize with Jackson. Keys
 * are the same ones the PrintScript TCK uses.
 */
final class PrintScriptRules {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private PrintScriptRules() {
    }

    static InputStream formatConfig(FormatterSupportedRules rules) {
        if (rules == null) {
            return null;
        }
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("enforce-spacing-before-colon-in-declaration", rules.hasPreAscriptionSpace());
        config.put("enforce-spacing-after-colon-in-declaration", rules.hasPostAscriptionSpace());
        config.put("enforce-spacing-around-equals", rules.isAssignationSpaced());
        config.put("indent-inside-if", rules.indentationInsideConditionals());
        config.put("line-breaks-after-println", rules.printlnSeparationLines());
        return toStream(config);
    }

    static InputStream lintConfig(LintSupportedRules rules) {
        if (rules == null) {
            return null;
        }
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("mandatory-variable-or-literal-in-println", rules.mandatoryVariableOrLiteralInPrintln());
        config.put("mandatory-variable-or-literal-in-readInput", rules.mandatoryVariableOrLiteralInReadInput());
        if (rules.identifierFormat() != null && !rules.identifierFormat().isBlank()) {
            config.put("identifier_format", rules.identifierFormat());
        }
        return toStream(config);
    }

    private static InputStream toStream(Map<String, Object> config) {
        try {
            return new ByteArrayInputStream(MAPPER.writeValueAsBytes(config));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize PrintScript rules", e);
        }
    }
}
