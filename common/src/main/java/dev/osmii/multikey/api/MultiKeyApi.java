package dev.osmii.multikey.api;

import dev.osmii.multikey.core.BindingManager;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Entry point for mods that want to integrate with MultiKey.
 * <p>
 * <b>You usually do not need this.</b> MultiKey drives the vanilla {@link KeyMapping} state, so existing code using
 * {@link KeyMapping#isDown()}, {@link KeyMapping#consumeClick()}, {@link KeyMapping#matches} and
 * {@link KeyMapping#getTranslatedKeyMessage()} keeps working with modifier, chord and multiple bindings.
 * <p>
 * Use this API to declare richer default bindings (e.g. a chord default), to read or change bindings, or to react to
 * triggers and profile switches. To declare defaults without any compile-time dependency, ship a
 * {@code META-INF/multikey/defaults.json} file in your mod jar instead (see the README).
 * <p>
 * Only touch this class after checking that the {@code multikey} mod is loaded, and check
 * {@link #API_VERSION} if you depend on methods added later. Everything here must be called on the client
 * (render) thread.
 */
public interface MultiKeyApi {
    /** Incremented when methods are added. Existing methods are never removed or changed within a major version. */
    int API_VERSION = 1;

    static MultiKeyApi get() {
        return BindingManager.get();
    }

    /** The current bindings of {@code mapping} in the active profile. Empty if unbound. Never null, immutable. */
    List<KeySequence> getBindings(KeyMapping mapping);

    /** Replaces the bindings of {@code mapping} in the active profile and saves the profile. */
    void setBindings(KeyMapping mapping, List<KeySequence> bindings);

    /** Restores the default bindings of {@code mapping} in the active profile. */
    void resetBindings(KeyMapping mapping);

    /** The default bindings of {@code mapping}, considering {@link #registerDefaultBindings}. */
    List<KeySequence> getDefaultBindings(KeyMapping mapping);

    /**
     * Declares the default bindings of the mapping with the given name ({@link KeyMapping#getName()}), replacing the
     * single default key given to the {@link KeyMapping} constructor. May be called before the mapping is created,
     * ideally during client initialization. An empty list means "unbound by default".
     */
    void registerDefaultBindings(String mappingName, List<KeySequence> defaults);

    default void registerDefaultBindings(KeyMapping mapping, KeySequence... defaults) {
        this.registerDefaultBindings(mapping.getName(), List.of(defaults));
    }

    /** Human readable form of all bindings of {@code mapping}, e.g. {@code Q, Ctrl+Q}. */
    Component getBindingsDisplayName(KeyMapping mapping);

    /**
     * The strokes of a chord that is currently in progress (e.g. {@code [Ctrl+K]} after pressing the first half of
     * {@code Ctrl+K Ctrl+D}), or an empty list.
     */
    List<KeyStroke> getPendingChord();

    /** Called in game whenever a binding of a mapping is pressed, right after the mapping has been set down. */
    void addTriggerListener(TriggerListener listener);

    void removeTriggerListener(TriggerListener listener);

    String getActiveProfile();

    /** Names of all profiles, sorted. */
    List<String> getProfiles();

    /** Switches to an existing profile. Returns false if no profile with that name exists. */
    boolean switchProfile(String name);

    /** Called after bindings changed, either through edits, profile switches or imports. */
    void addChangeListener(ChangeListener listener);

    void removeChangeListener(ChangeListener listener);

    @FunctionalInterface
    interface TriggerListener {
        void onTriggered(KeyMapping mapping, KeySequence binding);
    }

    @FunctionalInterface
    interface ChangeListener {
        /** @param mapping the mapping that changed, or {@code null} if many may have changed (e.g. profile switch) */
        void onBindingsChanged(@Nullable KeyMapping mapping);
    }
}
