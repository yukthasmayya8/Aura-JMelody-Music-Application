package aura.playback;

/**
 * Observable playback states, published by the single shared PlaybackService.
 * Theme rule (docs): only PLAYING applies a track theme; PAUSED retains it;
 * STOPPED/COMPLETED/ERROR/EMPTY restore the Default theme.
 */
public enum PlaybackState {
    EMPTY,
    PREPARING,
    READY,
    PLAYING,
    PAUSED,
    STOPPED,
    COMPLETED,
    ERROR
}
