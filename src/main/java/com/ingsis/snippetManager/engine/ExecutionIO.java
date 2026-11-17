package com.ingsis.snippetManager.engine;

import engine.InputSupplier;
import engine.OutputEmitter;
import java.util.Map;

/**
 * What a running snippet talks to: where println goes, where readInput reads from, and the
 * variables readEnv sees.
 */
public record ExecutionIO(OutputEmitter output, InputSupplier input, Map<String, String> envs) {}
