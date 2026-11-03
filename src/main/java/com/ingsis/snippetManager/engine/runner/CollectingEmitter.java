package com.ingsis.snippetManager.engine.runner;

import engine.OutputEmitter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Collects everything the snippet prints (println and readInput prompts), in
 * order.
 */
public final class CollectingEmitter implements OutputEmitter {

    private final List<String> outputs = new ArrayList<>();

    @Override
    public void emit(String value) {
        outputs.add(value == null ? "null" : value);
    }

    public List<String> outputs() {
        return Collections.unmodifiableList(outputs);
    }
}
