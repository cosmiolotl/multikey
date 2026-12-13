package dev.osmii.multikey.core;

import java.util.LinkedHashSet;
import java.util.Set;

/** Global (not per profile) MultiKey settings, stored in {@code config/multikey/settings.json}. */
public final class Settings {
    public String activeProfile = Profile.DEFAULT_NAME;
    /** How long to wait for the next stroke of a chord before giving up. */
    public int chordTimeoutMs = 2000;
    /** Show a hint with possible continuations while a chord is in progress. */
    public boolean showChordHint = true;
    /** Translation keys of the categories that are collapsed on the controls screen. */
    public Set<String> collapsedCategories = new LinkedHashSet<>();

    void sanitize() {
        if (this.activeProfile == null || this.activeProfile.isBlank()) {
            this.activeProfile = Profile.DEFAULT_NAME;
        }
        if (this.chordTimeoutMs < 200) {
            this.chordTimeoutMs = 200;
        }
        if (this.collapsedCategories == null) {
            this.collapsedCategories = new LinkedHashSet<>();
        }
    }
}
