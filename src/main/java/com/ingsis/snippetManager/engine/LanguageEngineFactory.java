package com.ingsis.snippetManager.engine;

import com.ingsis.snippetManager.engine.printscript.PrintScriptEngine;
import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import org.springframework.stereotype.Component;

@Component
public class LanguageEngineFactory {

    private final LanguageEngine printScript = new PrintScriptEngine();

    public LanguageEngine getEngine(SupportedLanguage language) {
        if (language == null) {
            throw new IllegalArgumentException("Language is required");
        }
        return switch (language) {
            case PRINTSCRIPT -> printScript;
            default -> throw new IllegalArgumentException("Language not supported: " + language);
        };
    }
}
