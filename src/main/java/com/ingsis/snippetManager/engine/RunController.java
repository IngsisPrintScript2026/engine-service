package com.ingsis.snippetManager.engine;

import com.ingsis.snippetManager.engine.dto.request.FormatRequestDTO;
import com.ingsis.snippetManager.engine.dto.request.LintRequestDTO;
import com.ingsis.snippetManager.engine.dto.request.RunSnippetRequestDTO;
import com.ingsis.snippetManager.engine.dto.request.SimpleRunSnippet;
import com.ingsis.snippetManager.engine.dto.request.TestRequestDTO;
import com.ingsis.snippetManager.engine.dto.response.RunSnippetResponseDTO;
import com.ingsis.snippetManager.engine.dto.response.TestResponseDTO;
import com.ingsis.snippetManager.engine.dto.response.ValidationResult;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import result.Result;

@RestController
@RequestMapping("/run")
public class RunController {

    private final SnippetRunnerService service;

    public RunController(SnippetRunnerService service) {
        this.service = service;
    }

    @PostMapping("/execute")
    public RunSnippetResponseDTO execute(@AuthenticationPrincipal Jwt jwt, @RequestBody RunSnippetRequestDTO dto) {
        return service.execute(dto.language(), dto.snippetId(), dto.version(), dto.inputs(), dto.envs());
    }

    @PostMapping("/format")
    public UUID format(@AuthenticationPrincipal Jwt jwt, @RequestBody FormatRequestDTO dto) {
        return Results.valueOrNull(service.format(dto.snippetId(), dto.formatId(), dto.version(),
                dto.formatterSupportedRules(), dto.language()));
    }

    @PostMapping("/analyze")
    public ValidationResult analyze(@AuthenticationPrincipal Jwt jwt, @RequestBody LintRequestDTO dto) {
        Result<String> result = service.analyze(dto.snippetId(), dto.version(), dto.rules(), dto.language());
        String message = result.isCorrect() ? Results.valueOrNull(result) : Results.errorOrNull(result);
        return new ValidationResult(message, result.isCorrect());
    }

    @PostMapping("/validate")
    public ValidationResult validate(@AuthenticationPrincipal Jwt jwt, @RequestBody SimpleRunSnippet dto) {
        Result<String> result = service.validate(dto.snippetId(), dto.language(), dto.version());
        return new ValidationResult(Results.errorOrNull(result), result.isCorrect());
    }

    @PostMapping("/test")
    public ResponseEntity<TestResponseDTO> test(@AuthenticationPrincipal Jwt jwt, @RequestBody TestRequestDTO dto) {
        return ResponseEntity.ok(service.test(dto));
    }
}
