package com.ingsis.snippetManager.interactive;

public enum InteractiveEventType {
    /** A line printed by the snippet (println or a readInput prompt). */
    OUTPUT,
    /** The snippet is blocked on readInput until the user sends a value. */
    INPUT_REQUEST,
    /** Execution ended; {@code errors} is empty if it finished correctly. */
    FINISHED
}
