package dev.osmii.multikey.core;

import dev.osmii.multikey.api.KeySequence;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A named set of keybinds. Only bindings that were explicitly set are stored; every other mapping uses its default,
 * so mods added later still get their default keys.
 */
public final class Profile {
    public static final String DEFAULT_NAME = "Default";

    private final String name;
    private final Map<String, List<KeySequence>> overrides = new LinkedHashMap<>();

    public Profile(String name) {
        this.name = name;
    }

    Profile(String name, Map<String, List<KeySequence>> overrides) {
        this(name);
        overrides.forEach(this::set);
    }

    public String name() {
        return this.name;
    }

    /** Explicitly set bindings, keyed by {@code KeyMapping#getName()}. An empty list means "unbound". */
    public Map<String, List<KeySequence>> overrides() {
        return Collections.unmodifiableMap(this.overrides);
    }

    public @Nullable List<KeySequence> get(String mapping) {
        return this.overrides.get(mapping);
    }

    public void set(String mapping, List<KeySequence> bindings) {
        this.overrides.put(mapping, List.copyOf(bindings));
    }

    public void clear(String mapping) {
        this.overrides.remove(mapping);
    }

    public Profile copy(String newName) {
        return new Profile(newName, this.overrides);
    }
}
