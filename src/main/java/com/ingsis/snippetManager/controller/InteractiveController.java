package com.ingsis.snippetManager.controller;

import com.ingsis.snippetManager.dto.interactive.InteractiveEventsResponse;
import com.ingsis.snippetManager.dto.interactive.InteractiveInputRequest;
import com.ingsis.snippetManager.dto.interactive.StartInteractiveRequest;
import com.ingsis.snippetManager.dto.interactive.StartInteractiveResponse;
import com.ingsis.snippetManager.interactive.InteractiveExecutionService;
import java.time.Duration;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * US #10. The session belongs to the user who started it (JWT subject).
 *
 * <pre>
 * POST /run/interactive                       → { sessionId }
 * GET  /run/interactive/{id}/events?from=N    → long polling (≤ 20 s) of events with seq ≥ N
 * POST /run/interactive/{id}/input {value}    → answers the pending readInput
 * </pre>
 */
@RestController
@RequestMapping("/run/interactive")
public class InteractiveController {

    private static final long MAX_WAIT_MS = 20_000;

    private final InteractiveExecutionService service;

    public InteractiveController(InteractiveExecutionService service) {
        this.service = service;
    }

    @PostMapping
    public StartInteractiveResponse start(
            @AuthenticationPrincipal Jwt jwt, @RequestBody StartInteractiveRequest request) {
        return new StartInteractiveResponse(service.start(jwt.getSubject(), request));
    }

    @GetMapping("/{sessionId}/events")
    public InteractiveEventsResponse events(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String sessionId,
            @RequestParam(defaultValue = "0") long from,
            @RequestParam(defaultValue = "20000") long waitMs) {
        long wait = Math.max(0, Math.min(waitMs, MAX_WAIT_MS));
        return service.events(jwt.getSubject(), sessionId, from, Duration.ofMillis(wait));
    }

    @PostMapping("/{sessionId}/input")
    public ResponseEntity<Void> input(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String sessionId,
            @RequestBody InteractiveInputRequest request) {
        service.sendInput(
                jwt.getSubject(),
                sessionId,
                request == null ? "" : request.value(),
                request == null ? null : request.index());
        return ResponseEntity.accepted().build();
    }
}
