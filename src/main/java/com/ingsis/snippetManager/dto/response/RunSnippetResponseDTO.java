package com.ingsis.snippetManager.dto.response;

import java.util.List;

public record RunSnippetResponseDTO(List<String> outputs, List<String> errors) {}
