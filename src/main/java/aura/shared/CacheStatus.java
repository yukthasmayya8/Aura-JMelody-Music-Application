package aura.shared;

/** Lifecycle of a Song's local audio file. Shared across the whole AURA app. */
public enum CacheStatus {
    UNKNOWN,
    NOT_CACHED,
    CACHING,
    CACHED,
    FAILED,
    NOT_PERMITTED
}
