package com.ingsis.snippetManager.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ingsis.snippetManager.engine.dto.response.LanguageDTO;
import com.ingsis.snippetManager.engine.printscript.PrintScriptEngine;
import com.ingsis.snippetManager.engine.supportedLanguage.SupportedLanguage;
import java.util.List;
import org.junit.jupiter.api.Test;

class LanguageEngineFactoryTest {

    private final LanguageEngineFactory factory = new LanguageEngineFactory();

    @Test
    void registersEachEngineUnderItsLanguage() {
        assertInstanceOf(PrintScriptEngine.class, factory.getEngine(SupportedLanguage.PRINTSCRIPT));
        assertThrows(
                IllegalArgumentException.class,
                () -> factory.getEngine(SupportedLanguage.JAVASCRIPT));
        assertThrows(IllegalArgumentException.class, () -> factory.getEngine(null));
    }

    @Test
    void describesTheLanguagesWithTheirVersions() {
        LanguageDTO printScript = factory.languages().get(0);

        assertEquals(SupportedLanguage.PRINTSCRIPT, printScript.language());
        assertEquals("PrintScript", printScript.name());
        assertEquals("pisp", printScript.extension());
        assertTrue(printScript.versions().containsAll(List.of("1.0", "1.1")));
        assertEquals(
                printScript.versions().get(printScript.versions().size() - 1),
                printScript.defaultVersion());
        assertEquals(1, factory.languages().size(), "JavaScript has no engine yet");
    }

    @Test
    void knowsWhichVersionsAreSupported() {
        assertTrue(factory.supports(SupportedLanguage.PRINTSCRIPT, "1.1"));
        assertFalse(factory.supports(SupportedLanguage.PRINTSCRIPT, "9.9"));
        assertFalse(factory.supports(SupportedLanguage.JAVASCRIPT, "1.0"));
        assertFalse(factory.supports(null, "1.0"));
    }

    @Test
    void twoEnginesForTheSameLanguageAreAMistake() {
        List<LanguageEngine> twice = List.of(new PrintScriptEngine(), new PrintScriptEngine());
        assertThrows(IllegalStateException.class, () -> new LanguageEngineFactory(twice));
    }

    @Test
    void theControllerListsTheLanguages() {
        assertEquals(factory.languages(), new LanguageController(factory).languages());
    }
}
