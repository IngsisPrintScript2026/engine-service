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
        RunSnippetResponseDTO run = engine.execute("let a: number = 2;\nprintln(a + 3);\nprintln(\"hola\");", "1.0",
                List.of(), Map.of());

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

        RunSnippetResponseDTO withEnv = engine.execute(code, "1.1", List.of(), Map.of("SNIPPET_VAR", "bar"));
        RunSnippetResponseDTO serverEnv = engine.execute("const value: string = readEnv(\"PATH\");\nprintln(value);",
                "1.1", List.of(), Map.of());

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
        FormatterSupportedRules rules = new FormatterSupportedRules(true, true, 4, true, 0);

        Result<String> formatted = engine.format("let a:number=1;", "1.0", rules);

        assertTrue(formatted.isCorrect(), () -> String.valueOf(Results.errorOrNull(formatted)));
        assertEquals("let a : number = 1;", Results.valueOrNull(formatted).trim());
    }

    @Test
    void analyzeReportsIdentifierFormatViolations() {
        LintSupportedRules camel = new LintSupportedRules(false, false, "camel case");

        Result<String> ok = engine.analyze("let myVar: number = 1;", "1.0", camel);
        Result<String> bad = engine.analyze("let my_var: number = 1;", "1.0", camel);

        assertTrue(ok.isCorrect(), () -> String.valueOf(Results.errorOrNull(ok)));
        assertFalse(bad.isCorrect());
    }
}
