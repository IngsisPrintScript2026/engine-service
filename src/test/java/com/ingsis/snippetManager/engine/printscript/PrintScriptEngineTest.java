package com.ingsis.snippetManager.engine.printscript;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ingsis.snippetManager.engine.Results;
import com.ingsis.snippetManager.engine.dto.response.RunSnippetResponseDTO;
import com.ingsis.snippetManager.engine.supportedRules.FormatterSupportedRules;
import com.ingsis.snippetManager.engine.supportedRules.LintSupportedRules;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import result.Result;

class PrintScriptEngineTest {

    private final PrintScriptEngine engine = new PrintScriptEngine();

    @Test
    void executesAndCollectsPrintlnOutputs() {
        RunSnippetResponseDTO run =
                engine.execute(
                        "let a: number = 2;\nprintln(a + 3);\nprintln(\"hola\");",
                        "1.0",
                        List.of(),
                        Map.of());

        assertEquals(List.of(), run.errors());
        assertEquals(List.of("5", "hola"), run.outputs());
    }

    @Test
    void readInputConsumesRequestInputsInOrder() {
        String code = "const name: string = readInput(\"Name:\");\nprintln(\"Hi \" + name);";

        RunSnippetResponseDTO run = engine.execute(code, "1.1", List.of("Ana"), Map.of());

        assertEquals(List.of(), run.errors());
        assertEquals("Hi Ana", run.outputs().get(run.outputs().size() - 1));
    }

    @Test
    void readEnvUsesRequestEnvsNotServerEnvironment() {
        String code = "const value: string = readEnv(\"SNIPPET_VAR\");\nprintln(value);";

        RunSnippetResponseDTO withEnv =
                engine.execute(code, "1.1", List.of(), Map.of("SNIPPET_VAR", "bar"));
        RunSnippetResponseDTO serverEnv =
                engine.execute(
                        "const value: string = readEnv(\"PATH\");\nprintln(value);",
                        "1.1",
                        List.of(),
                        Map.of());

        assertEquals(List.of("bar"), withEnv.outputs());
        assertFalse(serverEnv.errors().isEmpty(), "server env vars must not leak into snippets");
    }

    @Test
    void validateReportsInvalidSnippetWithoutThrowing() {
        Result<String> valid = engine.validate("let a: number = 1;\nprintln(a);", "1.0");
        Result<String> invalid = engine.validate("let a: number = \"text\";", "1.0");

        assertTrue(valid.isCorrect());
        assertFalse(invalid.isCorrect());
        assertNotNull(Results.errorOrNull(invalid));
    }

    @Test
    void unknownVersionIsAnErrorResult() {
        assertFalse(engine.validate("println(1);", "9.9").isCorrect());
        assertFalse(engine.execute("println(1);", "9.9", List.of(), Map.of()).errors().isEmpty());
    }

    @Test
    void formatAppliesRules() {
        FormatterSupportedRules rules =
                new FormatterSupportedRules(
                        Map.of(
                                "enforce-spacing-before-colon-in-declaration",
                                true,
                                "enforce-spacing-after-colon-in-declaration",
                                true,
                                "enforce-spacing-around-equals",
                                true,
                                "indent-inside-if",
                                4,
                                "line-breaks-after-println",
                                0));

        Result<String> formatted = engine.format("let a:number=1;", "1.0", rules);

        assertTrue(formatted.isCorrect(), () -> String.valueOf(Results.errorOrNull(formatted)));
        assertEquals("let a : number = 1;", Results.valueOrNull(formatted).trim());
    }

    @Test
    void analyzeReportsIdentifierFormatViolations() {
        LintSupportedRules camel =
                new LintSupportedRules(Map.of("identifier_format", "camel case"));

        Result<String> ok = engine.analyze("let myVar: number = 1;", "1.0", camel);
        Result<String> bad = engine.analyze("let my_var: number = 1;", "1.0", camel);

        assertTrue(ok.isCorrect(), () -> String.valueOf(Results.errorOrNull(ok)));
        assertFalse(bad.isCorrect());
    }

    @Test
    void formatPassesAnyPrintScriptRuleThrough() {
        // A rule the old fixed record could not express.
        FormatterSupportedRules rules =
                new FormatterSupportedRules(
                        Map.of("if-brace-below-line", true, "indent-inside-if", 2));

        Result<String> formatted = engine.format("if (true) {\nprintln(1);\n}", "1.1", rules);

        assertTrue(formatted.isCorrect(), () -> String.valueOf(Results.errorOrNull(formatted)));
        assertTrue(
                Results.valueOrNull(formatted).contains(")\n{"),
                () -> Results.valueOrNull(formatted));
    }

    @Test
    void rulesTravelAsAPlainJsonObject() throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper mapper =
                new com.fasterxml.jackson.databind.ObjectMapper();
        LintSupportedRules rules =
                new LintSupportedRules(Map.of("identifier_format", "snake case"));

        String json = mapper.writeValueAsString(rules);

        assertEquals("{\"identifier_format\":\"snake case\"}", json);
        assertEquals(rules, mapper.readValue(json, LintSupportedRules.class));
    }

    @Test
    void noRulesMeansNoConfigFile() {
        org.junit.jupiter.api.Assertions.assertNull(PrintScriptRules.formatConfig(null));
        org.junit.jupiter.api.Assertions.assertNull(PrintScriptRules.lintConfig(null));
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class,
                () ->
                        PrintScriptRules.formatConfig(
                                new FormatterSupportedRules(Map.of("x", new Object()))));
    }

    @Test
    void knowsItsLanguageAndTheVersionsOfTheLibrary() {
        assertEquals(
                com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage.PRINTSCRIPT,
                engine.language());
        assertEquals("1.0", engine.versions().get(0));
        assertTrue(engine.versions().contains("1.1"));
    }

    @Test
    void readEnvOnlySeesTheRequestEnvs() {
        var run =
                engine.execute(
                        "const n: string = readEnv(\"NOMBRE\");\nprintln(n);\n",
                        "1.1",
                        java.util.List.of(),
                        java.util.Map.of("NOMBRE", "Ana"));

        assertEquals(java.util.List.of("Ana"), run.outputs());
        assertTrue(run.errors().isEmpty());
    }
}
