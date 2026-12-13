package dev.osmii.multikey.core;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import dev.osmii.multikey.api.KeySequence;
import dev.osmii.multikey.api.KeyStroke;
import dev.osmii.multikey.api.Modifier;
import dev.osmii.multikey.mixin.ToggleKeyMappingAccessor;
import dev.osmii.multikey.platform.Platform;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ToggleKeyMapping;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/**
 * Replaces vanilla's key → mapping dispatch ({@code KeyMapping.set/click}) with one that understands modifiers,
 * chords and multiple bindings per mapping.
 * <p>
 * Rules:
 * <ul>
 *     <li>A single-stroke binding matches when its key is pressed and all of its modifiers are held. Extra held
 *     modifiers are allowed (so sneaking with Shift does not stop W from working), but if several bindings match the
 *     same key, only the most specific ones (most modifiers) fire: with Q and Ctrl+Q bound to different controls,
 *     Ctrl+Q only fires the latter.</li>
 *     <li>Chord strokes must match their modifiers exactly. While a chord is in progress only exactly matching
 *     single-stroke bindings fire, and completing a chord suppresses single-stroke bindings for that key press.</li>
 *     <li>A mapping stays down while any of the keys that triggered it are held and their modifiers stay held.</li>
 *     <li>Nothing matches while a keybind is being recorded.</li>
 * </ul>
 */
public final class InputEngine {
    private static final InputEngine INSTANCE = new InputEngine();

    private final Map<InputConstants.Key, List<Binding>> singles = new HashMap<>();
    private final List<Binding> chords = new ArrayList<>();
    private boolean indexStale = true;
    private int indexedSize = -1;

    private final List<KeyStroke> pending = new ArrayList<>();
    private long lastStrokeTime;
    private @Nullable Resolution current;
    private boolean recording;

    private final Set<InputConstants.Key> held = new HashSet<>();
    private final Map<InputConstants.Key, List<Trigger>> triggers = new HashMap<>();
    private final Map<KeyMapping, Integer> activeCount = new IdentityHashMap<>();
    private final Map<InputConstants.Key, List<KeyMapping>> clickTargets = new HashMap<>();

    private InputEngine() {
    }

    public static InputEngine get() {
        return INSTANCE;
    }

    private record Trigger(KeyMapping mapping, KeyStroke stroke) {
    }

    /** @param chordDriven whether chord state decided the winners (completed or in-progress chord) */
    private record Resolution(InputConstants.Key key, List<Binding> winners, boolean chordDriven) {
    }

    private record ChordMatch(List<Binding> completed, boolean isPrefix) {
    }

    /** Called by {@link BindingManager} before any listener. */
    void onBindingsChanged() {
        this.indexStale = true;
    }

    public void setRecording(boolean recording) {
        this.recording = recording;
    }

    private void ensureIndex() {
        int size = BindingManager.allMappings().size();
        if (!this.indexStale && this.indexedSize == size) {
            return;
        }
        BindingManager manager = BindingManager.get();
        this.singles.clear();
        this.chords.clear();
        for (KeyMapping mapping : List.copyOf(BindingManager.allMappings())) {
            for (KeySequence sequence : manager.getBindings(mapping)) {
                Binding binding = new Binding(mapping, sequence);
                if (sequence.isChord()) {
                    this.chords.add(binding);
                } else {
                    this.singles.computeIfAbsent(sequence.first().key(), k -> new ArrayList<>()).add(binding);
                }
            }
        }
        this.indexStale = false;
        this.indexedSize = size;
    }

    /**
     * Called at the very start of keyboard/mouse handling, in game or in a screen.
     *
     * @param action      GLFW action (0 release, 1 press, 2 repeat)
     * @param trackChords false while typing into a text field
     */
    public void onRawInput(InputConstants.Key key, int action, boolean trackChords) {
        this.current = null;
        if (action != InputConstants.PRESS || key.equals(InputConstants.UNKNOWN)) {
            return;
        }
        this.ensureIndex();
        KeyStroke stroke = KeyStroke.ofMask(key, heldModifierMask());
        this.current = trackChords && !this.recording
            ? this.advanceChord(stroke)
            : new Resolution(key, this.resolveSingles(stroke, false, true), false);
    }

    private Resolution advanceChord(KeyStroke stroke) {
        long now = Util.getMillis();
        this.expireChord(now);
        List<KeyStroke> candidate = new ArrayList<>(this.pending);
        candidate.add(stroke);
        ChordMatch match = this.matchChords(candidate);
        if (!match.completed().isEmpty()) {
            this.pending.clear();
            return new Resolution(stroke.key(), match.completed(), true);
        }
        if (match.isPrefix()) {
            this.pending.clear();
            this.pending.addAll(candidate);
            this.lastStrokeTime = now;
            return new Resolution(stroke.key(), this.resolveSingles(stroke, true, true), true);
        }
        if (Modifier.ofKey(stroke.key()) != null) {
            // Pressing a modifier on its way to the next stroke must not cancel the chord.
            boolean inChord = !this.pending.isEmpty();
            return new Resolution(stroke.key(), this.resolveSingles(stroke, inChord, true), inChord);
        }
        if (!this.pending.isEmpty()) {
            this.pending.clear();
            if (this.matchChords(List.of(stroke)).isPrefix()) {
                this.pending.add(stroke);
                this.lastStrokeTime = now;
                return new Resolution(stroke.key(), this.resolveSingles(stroke, true, true), true);
            }
        }
        return new Resolution(stroke.key(), this.resolveSingles(stroke, false, true), false);
    }

    private void expireChord(long now) {
        if (!this.pending.isEmpty() && now - this.lastStrokeTime > BindingManager.get().settings().chordTimeoutMs) {
            this.pending.clear();
        }
    }

    private ChordMatch matchChords(List<KeyStroke> candidate) {
        List<Binding> completed = new ArrayList<>();
        boolean prefix = false;
        for (Binding binding : this.chords) {
            KeySequence sequence = binding.sequence();
            if (!sequence.startsWith(candidate) || !Platform.INSTANCE.isContextActive(binding.mapping())) {
                continue;
            }
            if (sequence.length() == candidate.size()) {
                completed.add(binding);
            } else {
                prefix = true;
            }
        }
        return new ChordMatch(completed, prefix);
    }

    /**
     * @param exactOnly      only bindings whose modifiers equal the held ones
     * @param respectContext ignore mappings whose (NeoForge/Forge) conflict context is inactive
     */
    private List<Binding> resolveSingles(KeyStroke stroke, boolean exactOnly, boolean respectContext) {
        List<Binding> candidates = this.singles.get(stroke.key());
        if (candidates == null) {
            return List.of();
        }
        List<Binding> winners = new ArrayList<>();
        int best = -1;
        for (Binding binding : candidates) {
            KeyStroke bound = binding.sequence().first();
            boolean matches = exactOnly ? bound.equals(stroke) : bound.matchesLoosely(stroke.key(), stroke.modifierMask());
            if (!matches || respectContext && !Platform.INSTANCE.isContextActive(binding.mapping())) {
                continue;
            }
            int specificity = bound.specificity();
            if (specificity > best) {
                best = specificity;
                winners.clear();
            }
            if (specificity == best) {
                winners.add(binding);
            }
        }
        return winners;
    }

    private List<Binding> resolutionFor(InputConstants.Key key) {
        if (this.current != null && this.current.key().equals(key)) {
            return this.current.winners();
        }
        this.ensureIndex();
        return this.resolveSingles(KeyStroke.ofMask(key, heldModifierMask()), false, true);
    }

    /** Implementation of {@link KeyMapping#matches} / {@link KeyMapping#matchesMouse} used by screens. */
    public boolean matches(KeyMapping mapping, InputConstants.Key key) {
        if (this.recording) {
            return false; // vanilla checks F11, F2 etc. before the screen sees the key
        }
        List<Binding> winners;
        if (this.current != null && this.current.key().equals(key) && this.current.chordDriven()) {
            winners = this.current.winners();
        } else {
            // Like vanilla matches(): independent of conflict contexts (NeoForge/Forge check those separately).
            this.ensureIndex();
            winners = this.resolveSingles(KeyStroke.ofMask(key, heldModifierMask()), false, false);
        }
        for (Binding binding : winners) {
            if (binding.mapping() == mapping) {
                return true;
            }
        }
        return false;
    }

    public void onSet(InputConstants.Key key, boolean down) {
        if (down) {
            if (!this.held.add(key)) {
                return; // key repeat; vanilla follows up with click()
            }
            List<Binding> winners = this.resolutionFor(key);
            BindingManager manager = BindingManager.get();
            for (Binding binding : winners) {
                this.activate(key, binding.mapping(), binding.sequence().last());
                manager.fireTriggered(binding.mapping(), binding.sequence());
            }
            this.clickTargets.put(key, distinctMappings(winners));
        } else {
            this.held.remove(key);
            this.clickTargets.remove(key);
            List<Trigger> released = this.triggers.remove(key);
            if (released != null) {
                released.forEach(trigger -> this.deactivate(trigger.mapping()));
            }
            if (Modifier.ofKey(key) != null) {
                this.releaseTriggersMissingModifiers();
            }
        }
    }

    public void onClick(InputConstants.Key key) {
        List<KeyMapping> targets = this.clickTargets.get(key);
        if (targets == null) {
            // Somebody called KeyMapping.click without KeyMapping.set; behave like vanilla and click whatever matches.
            targets = distinctMappings(this.resolutionFor(key));
        }
        for (KeyMapping mapping : targets) {
            KeyMappingAccess.of(mapping).multikey$click();
        }
    }

    private static List<KeyMapping> distinctMappings(List<Binding> bindings) {
        return bindings.stream().map(Binding::mapping).distinct().toList();
    }

    /** Replacement for {@code KeyMapping.setAll()}: re-sync held keyboard keys, e.g. after closing a screen. */
    public void onSetAll() {
        this.clearHeldState();
        this.ensureIndex();
        Window window = Minecraft.getInstance().getWindow();
        int modifiers = heldModifierMask();
        Set<KeyMapping> keyboardBound = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Map.Entry<InputConstants.Key, List<Binding>> entry : this.singles.entrySet()) {
            InputConstants.Key key = entry.getKey();
            if (key.getType() != InputConstants.Type.KEYSYM) {
                continue;
            }
            entry.getValue().forEach(binding -> keyboardBound.add(binding.mapping()));
            if (!InputConstants.isKeyDown(window, key.getValue())) {
                continue;
            }
            for (Binding binding : this.resolveSingles(KeyStroke.ofMask(key, modifiers), false, true)) {
                if (!needsToggle(binding.mapping())) {
                    this.held.add(key);
                    this.activate(key, binding.mapping(), binding.sequence().first());
                }
            }
        }
        for (KeyMapping mapping : keyboardBound) {
            if (!needsToggle(mapping) && !this.activeCount.containsKey(mapping)) {
                mapping.setDown(false);
            }
        }
    }

    private static boolean needsToggle(KeyMapping mapping) {
        return mapping instanceof ToggleKeyMapping toggle && ((ToggleKeyMappingAccessor) toggle).multikey$getNeedsToggle().getAsBoolean();
    }

    /** Called after {@code KeyMapping.releaseAll()}, which already released every mapping. */
    public void onReleaseAll() {
        this.clearHeldState();
    }

    /** Forgets held keys and the pending chord, which may belong to bindings of the previous profile. */
    void reset() {
        this.pending.clear();
        this.current = null;
        for (KeyMapping mapping : this.activeCount.keySet()) {
            mapping.setDown(false);
        }
        this.clearHeldState();
    }

    public void tick() {
        this.expireChord(Util.getMillis());
    }

    public List<KeyStroke> pendingChord() {
        return List.copyOf(this.pending);
    }

    public List<Binding> pendingContinuations() {
        if (this.pending.isEmpty()) {
            return List.of();
        }
        List<Binding> result = new ArrayList<>();
        for (Binding binding : this.chords) {
            if (binding.sequence().length() > this.pending.size() && binding.sequence().startsWith(this.pending)
                && Platform.INSTANCE.isContextActive(binding.mapping())) {
                result.add(binding);
            }
        }
        return result;
    }

    private void activate(InputConstants.Key key, KeyMapping mapping, KeyStroke stroke) {
        this.triggers.computeIfAbsent(key, k -> new ArrayList<>()).add(new Trigger(mapping, stroke));
        if (this.activeCount.merge(mapping, 1, Integer::sum) == 1) {
            mapping.setDown(true);
        }
    }

    private void deactivate(KeyMapping mapping) {
        Integer count = this.activeCount.get(mapping);
        if (count == null) {
            return;
        }
        if (count <= 1) {
            this.activeCount.remove(mapping);
            mapping.setDown(false);
        } else {
            this.activeCount.put(mapping, count - 1);
        }
    }

    private void releaseTriggersMissingModifiers() {
        int modifiers = heldModifierMask();
        for (Iterator<Map.Entry<InputConstants.Key, List<Trigger>>> it = this.triggers.entrySet().iterator(); it.hasNext(); ) {
            List<Trigger> list = it.next().getValue();
            list.removeIf(trigger -> {
                if ((trigger.stroke().modifierMask() & ~modifiers) != 0) {
                    this.deactivate(trigger.mapping());
                    return true;
                }
                return false;
            });
            if (list.isEmpty()) {
                it.remove();
            }
        }
    }

    private void clearHeldState() {
        this.held.clear();
        this.triggers.clear();
        this.activeCount.clear();
        this.clickTargets.clear();
    }

    public static int heldModifierMask() {
        Window window = Minecraft.getInstance().getWindow();
        int mask = 0;
        for (Modifier modifier : Modifier.values()) {
            if (InputConstants.isKeyDown(window, modifier.leftKey()) || InputConstants.isKeyDown(window, modifier.rightKey())) {
                mask |= modifier.glfwMask();
            }
        }
        return mask;
    }
}
