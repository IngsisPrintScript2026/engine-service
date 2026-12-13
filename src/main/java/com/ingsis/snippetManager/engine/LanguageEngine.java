package com.ingsis.snippetManager.engine;

import com.ingsis.snippetManager.engine.dto.response.RunSnippetResponseDTO;
import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import com.ingsis.snippetManager.engine.supportedRules.FormatterSupportedRules;
import com.ingsis.snippetManager.engine.supportedRules.LintSupportedRules;
import java.util.List;
import java.util.Map;
import result.Result;

/**
 * Operations the platform needs from a language implementation. PrintScript is the only one for
 * now; a new language only has to provide another implementation (a Spring bean): {@link
 * LanguageEngineFactory} registers every engine under its {@link #language()}.
 */
public interface LanguageEngine {

    /** The language this engine runs; the factory registers it under this key. */
    SupportedLanguage language();

    /** Versions of the language a snippet can be written in, oldest first (the last is default). */
    List<String> versions();

    /**
     * Syntax + semantic check without executing. On failure the error carries the rule, line and
     * column.
     */
    Result<String> validate(String code, String version);

    RunSnippetResponseDTO execute(
            String code, String version, List<String> inputs, Map<String, String> envs);

    /**
     * Streaming execution (US #10): every printed line goes to {@code output} as soon as it is
     * evaluated, and each readInput asks {@code input}, which may block until the user answers.
     * Returns the execution errors (empty if it finished correctly).
     */
    List<String> execute(String code, String version, ExecutionIO io);

    /** On success the value is the formatted source. */
    Result<String> format(String code, String version, FormatterSupportedRules rules);

    /** On failure the error lists one violation per line. */
    Result<String> analyze(String code, String version, LintSupportedRules rules);
}
