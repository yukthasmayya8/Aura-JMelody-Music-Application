package aura.util;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Item 9 — one {@link java.util.logging} entry point for the whole app.
 *
 * <p>Honesty rule: warnings/errors are never swallowed silently — anything
 * caught and handled is also logged here (console by default; the handler
 * list is where a file handler would be attached later). No third-party
 * logging libraries (project stack: Java 17 + JavaFX + Maven + JUnit only).
 */
public final class AuraLog {

    private AuraLog() {}

    private static final Logger LOG = Logger.getLogger("aura");

    /** Informational lifecycle event (startup, restore, export…). */
    public static void info(String msg) {
        LOG.info(msg);
    }

    /** A recoverable problem the user is also told about in the UI. */
    public static void warn(String msg) {
        LOG.warning(msg);
    }

    /** A handled failure: message + real cause, never dropped. */
    public static void warn(String msg, Throwable cause) {
        LOG.log(Level.WARNING, msg, cause);
    }

    /** An unexpected failure that was still handled (fallback ran). */
    public static void error(String msg, Throwable cause) {
        LOG.log(Level.SEVERE, msg, cause);
    }
}
