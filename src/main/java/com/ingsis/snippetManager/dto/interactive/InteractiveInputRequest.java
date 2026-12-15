package com.ingsis.snippetManager.dto.interactive;

/** index: 0-based position of the input, so retries of the same input are idempotent. Optional. */
public record InteractiveInputRequest(String value, Long index) {}
