package com.ingsis.snippetManager.engine;

import com.ingsis.snippetManager.engine.dto.response.LanguageDTO;
import com.ingsis.snippetManager.engine.printscript.PrintScriptEngine;
import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Every {@link LanguageEngine} bean, by the language it runs. Adding a language is adding an
 * engine: it shows up in {@link #languages()} (and so in the UI) with its versions.
 */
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

    /** PrintScript only (tests and code that runs without Spring). */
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

    /** Whether the language has an engine and the version is one of its versions. */
    public boolean supports(SupportedLanguage language, String version) {
        LanguageEngine engine = language == null ? null : engines.get(language);
        return engine != null && engine.versions().contains(version);
    }

    /** The languages that can be used, with their file extension and versions. */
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
