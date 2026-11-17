package com.ingsis.snippetManager.inbox;

/** What to do with the requests of one type. Results are JSON events. */
public interface InboxHandler {

    InboxType type();

    /**
     * Runs the request and returns the result event. Throwing means "could not be processed now":
     * it will be tried again.
     */
    String handle(String payload) throws Exception;

    /** Result event for a request given up after too many attempts. */
    String failure(String payload, String reason) throws Exception;

    /** Sends the result event back. Must throw if it could not be sent. */
    void publish(String result);
}
