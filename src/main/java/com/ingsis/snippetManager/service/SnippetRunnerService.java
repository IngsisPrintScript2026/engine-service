package com.ingsis.snippetManager.service;

import com.ingsis.snippetManager.client.AssetService;
import com.ingsis.snippetManager.dto.event.test.SnippetTestStatus;
import com.ingsis.snippetManager.dto.request.FormatRequestDTO;
import com.ingsis.snippetManager.dto.request.RunSnippetRequestDTO;
import com.ingsis.snippetManager.dto.request.TestRequestDTO;
import com.ingsis.snippetManager.dto.response.RunSnippetResponseDTO;
import com.ingsis.snippetManager.dto.response.TestResponseDTO;
import com.ingsis.snippetManager.engine.LanguageEngineFactory;
import com.ingsis.snippetManager.engine.Results;
import com.ingsis.snippetManager.engine.language.SupportedLanguage;
import com.ingsis.snippetManager.engine.rules.LintSupportedRules;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import result.Result;

@Service
public class SnippetRunnerService {

    private static final Logger logger = LoggerFactory.getLogger(SnippetRunnerService.class);
    private static final String NOT_FOUND = "Snippet not found";

    private final AssetService assetService;
    private final LanguageEngineFactory languageEngineFactory;

    public SnippetRunnerService(
            AssetService assetService, LanguageEngineFactory languageEngineFactory) {
        this.assetService = assetService;
        this.languageEngineFactory = languageEngineFactory;
    }

    public RunSnippetResponseDTO execute(RunSnippetRequestDTO dto) {
        String code = loadSnippet(dto.snippetId());
        if (code == null) {
            return new RunSnippetResponseDTO(List.of(), List.of(NOT_FOUND));
        }
        return languageEngineFactory
                .getEngine(dto.language())
                .execute(code, dto.version(), dto.inputs(), dto.envs());
    }

    public Result<UUID> format(FormatRequestDTO dto) {
        UUID snippetId = dto.snippetId();
        String code = loadSnippet(snippetId);
        if (code == null) {
            return Result.failure(NOT_FOUND);
        }
        Result<String> formatted =
                languageEngineFactory
                        .getEngine(dto.language())
                        .format(code, dto.version(), dto.formatterSupportedRules());
        String content = Results.valueOrNull(formatted);
        if (content == null) {
            logger.info("Format failed for {}: {}", snippetId, Results.errorOrNull(formatted));
            return Result.failure("Failed to format: " + Results.errorOrNull(formatted));
        }
        logger.info("Formatted snippet {} (format request {})", snippetId, dto.formatId());
        // The formatted copy has its own slot (formatId): the original stays as
        // written, so both can be downloaded (US #13).
        return saveSnippet(dto.formatId(), content);
    }

    public Result<String> analyze(
            UUID snippetId, String version, LintSupportedRules rules, SupportedLanguage language) {
        String code = loadSnippet(snippetId);
        if (code == null) {
            return Result.failure(NOT_FOUND);
        }
        return languageEngineFactory.getEngine(language).analyze(code, version, rules);
    }

    /**
     * Parser validation only (syntax + semantics), without executing the snippet. The error
     * includes the violated rule, line and column, as US #1/#2 require.
     */
    public Result<String> validate(UUID snippetId, SupportedLanguage language, String version) {
        String code = loadSnippet(snippetId);
        if (code == null) {
            return Result.failure(NOT_FOUND);
        }
        Result<String> result = languageEngineFactory.getEngine(language).validate(code, version);
        if (!result.isCorrect()) {
            logger.info("Invalid snippet {}: {}", snippetId, Results.errorOrNull(result));
        }
        return result;
    }

    public TestResponseDTO test(TestRequestDTO dto) {
        try {
            RunSnippetResponseDTO execution =
                    execute(
                            new RunSnippetRequestDTO(
                                    dto.snippetId(),
                                    dto.language(),
                                    dto.inputs(),
                                    dto.version(),
                                    dto.envs()));
            return compare(execution, dto.outputs());
        } catch (RuntimeException ex) {
            return new TestResponseDTO(
                    List.of(),
                    List.of("Internal test error: " + ex.getMessage()),
                    SnippetTestStatus.FAILED);
        }
    }

    private TestResponseDTO compare(RunSnippetResponseDTO execution, List<String> expected) {
        if (!execution.errors().isEmpty()) {
            return new TestResponseDTO(
                    execution.outputs(), execution.errors(), SnippetTestStatus.FAILED);
        }
        if (!normalize(execution.outputs()).equals(normalize(expected))) {
            return new TestResponseDTO(
                    execution.outputs(), List.of("Output mismatch"), SnippetTestStatus.FAILED);
        }
        return new TestResponseDTO(execution.outputs(), List.of(), SnippetTestStatus.PASSED);
    }

    private String loadSnippet(UUID id) {
        ResponseEntity<String> response = assetService.getSnippet(id);
        if (response == null || !response.getStatusCode().is2xxSuccessful()) {
            return null;
        }
        return response.getBody();
    }

    private Result<UUID> saveSnippet(UUID snippetId, String formattedContent) {
        try {
            assetService.saveSnippet(snippetId, formattedContent);
            return Result.success(snippetId);
        } catch (RuntimeException e) {
            return Result.failure("Failed to save snippet");
        }
    }

    private List<String> normalize(List<String> outputs) {
        if (outputs == null) {
            return List.of();
        }
        return outputs.stream()
                .map(s -> s == null ? "null" : s.replace("\r\n", "\n").trim())
                .toList();
    }
}
