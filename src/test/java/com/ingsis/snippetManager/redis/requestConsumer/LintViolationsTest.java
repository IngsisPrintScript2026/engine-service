package com.ingsis.snippetManager.redis.requestConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ingsis.snippetManager.engine.printscript.PrintScriptEngine;
import com.ingsis.snippetManager.engine.supportedRules.LintSupportedRules;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import result.Result;

/** US #6: the lint result sent to snippet-service carries one entry per broken rule. */
class LintViolationsTest {

    @Test
    void passedLintHasNoViolations() {
        assertEquals(
                List.of(), LintRequestConsumer.violationsOf(Result.success("SCA analysis passed")));
    }

    @Test
    void splitsOneViolationPerLineIgnoringBlanks() {
        Result<String> failed = Result.failure("rule A at line 1\n\n  rule B at line 2  \n");

        assertEquals(
                List.of("rule A at line 1", "rule B at line 2"),
                LintRequestConsumer.violationsOf(failed));
    }

    @Test
    void realPrintScriptViolationsMentionTheBrokenIdentifier() {
        Result<String> lint =
                new PrintScriptEngine()
                        .analyze(
                                "let my_var: number = 1;\nlet other_var: number = 2;",
                                "1.0",
                                new LintSupportedRules(Map.of("identifier_format", "camel case")));

        List<String> violations = LintRequestConsumer.violationsOf(lint);

        assertFalse(lint.isCorrect());
        assertEquals(2, violations.size(), () -> violations.toString());
        assertTrue(violations.get(0).contains("my_var"), () -> violations.toString());
    }
}
