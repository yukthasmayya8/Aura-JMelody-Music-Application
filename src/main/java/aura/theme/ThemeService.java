package aura.theme;

import aura.shared.Song;

/**
 * Shared theme contract. Implementations must be deterministic and explainable:
 * for a given Song the same Theme (and reason) must always be produced.
 * The priority order themeKey → genre → moods → Default is fixed
 * (see {@link DefaultThemeService}).
 */
public interface ThemeService {

    /** Theme for a song using priority themeKey → genre → first matching mood → Default. */
    Theme resolve(Song song);

    /** The balanced dark-navy fallback atmosphere. */
    Theme defaultTheme();
}
