package com.ingsis.snippetManager.engine;

import engine.InputSupplier;
import engine.OutputEmitter;
import java.util.Map;

public record ExecutionIO(OutputEmitter output, InputSupplier input, Map<String, String> envs) {}
