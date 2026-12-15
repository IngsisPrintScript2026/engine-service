package com.ingsis.snippetManager.engine;

import com.ingsis.snippetManager.dto.response.RunSnippetResponseDTO;
import com.ingsis.snippetManager.engine.language.SupportedLanguage;
import com.ingsis.snippetManager.engine.rules.FormatterSupportedRules;
import com.ingsis.snippetManager.engine.rules.LintSupportedRules;
import java.util.List;
import java.util.Map;
import result.Result;

public interface LanguageEngine {

    SupportedLanguage language();

    List<String> versions();

    Result<String> validate(String code, String version);

    RunSnippetResponseDTO execute(
            String code, String version, List<String> inputs, Map<String, String> envs);

    List<String> execute(String code, String version, ExecutionIO io);

    Result<String> format(String code, String version, FormatterSupportedRules rules);

    Result<String> analyze(String code, String version, LintSupportedRules rules);
}
