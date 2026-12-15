package com.ingsis.snippetManager.dto.response;

import com.ingsis.snippetManager.dto.event.test.SnippetTestStatus;
import java.util.List;

public record TestResponseDTO(
        List<String> outputs, List<String> errors, SnippetTestStatus status) {}
