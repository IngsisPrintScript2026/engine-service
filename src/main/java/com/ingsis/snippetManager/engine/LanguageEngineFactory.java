package com.ingsis.snippetManager.engine;

import com.ingsis.snippetManager.dto.response.LanguageDTO;
import com.ingsis.snippetManager.engine.language.SupportedLanguage;
import com.ingsis.snippetManager.engine.printscript.PrintScriptEngine;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class LanguageEngineFactory {

    private final Map<SupportedLanguage, LanguageEngine> engines =
            new EnumMap<>(SupportedLanguage.class);

    @Autowired
    public LanguageEngineFactory(List<LanguageEngine> available) {
        for (LanguageEngine engine : available) {
            if (engines.putIfAbsent(engine.language(), engine) != null) {
                throw new IllegalStateException("Two engines for " + engine.language());
            }
        }
    }

    public LanguageEngineFactory() {
        this(List.of(new PrintScriptEngine()));
    }

    public LanguageEngine getEngine(SupportedLanguage language) {
        if (language == null) {
            throw new IllegalArgumentException("Language is required");
        }
        LanguageEngine engine = engines.get(language);
        if (engine == null) {
            throw new IllegalArgumentException("Language not supported: " + language);
        }
        return engine;
    }

    public List<LanguageDTO> languages() {
        return engines.values().stream().map(LanguageEngineFactory::describe).toList();
    }

    private static LanguageDTO describe(LanguageEngine engine) {
        List<String> versions = engine.versions();
        return new LanguageDTO(
                engine.language(),
                engine.language().getFileType().language(),
                engine.language().getFileType().extension(),
                versions,
                versions.isEmpty() ? null : versions.get(versions.size() - 1));
    }
}
