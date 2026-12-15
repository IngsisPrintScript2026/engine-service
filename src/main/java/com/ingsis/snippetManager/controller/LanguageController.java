package com.ingsis.snippetManager.controller;

import com.ingsis.snippetManager.dto.response.LanguageDTO;
import com.ingsis.snippetManager.engine.LanguageEngineFactory;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LanguageController {

    private final LanguageEngineFactory engines;

    public LanguageController(LanguageEngineFactory engines) {
        this.engines = engines;
    }

    @GetMapping("/languages")
    public List<LanguageDTO> languages() {
        return engines.languages();
    }
}
