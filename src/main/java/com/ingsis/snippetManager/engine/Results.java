package com.ingsis.snippetManager.engine;

import result.CorrectResult;
import result.IncorrectResult;
import result.Result;

/**
 * Accessors for PrintScript's sealed {@link Result} (CorrectResult#value /
 * IncorrectResult#error).
 */
public final class Results {

    private Results() {
    }

    public static <T> T valueOrNull(Result<T> result) {
        if (result instanceof CorrectResult<T> correct) {
            return correct.value();
        }
        return null;
    }

    public static String errorOrNull(Result<?> result) {
        if (result instanceof IncorrectResult<?> incorrect) {
            return incorrect.error();
        }
        return null;
    }
}
