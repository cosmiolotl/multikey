package dev.osmii.multikey.core;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import dev.osmii.multikey.api.KeySequence;
import dev.osmii.multikey.api.KeyStroke;
import dev.osmii.multikey.api.Modifier;
import dev.osmii.multikey.mixin.KeyMappingAccessor;
import dev.osmii.multikey.mixin.ToggleKeyMappingAccessor;
import dev.osmii.multikey.platform.Platform;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ToggleKeyMapping;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

public final class InputEngine {
    public record Binding(KeyMapping mapping, KeySequence sequence) {
    }

    private record Trigger(KeyMapping mapping, KeyStroke stroke) {
    }

    private record Resolution(InputConstants.Key key, List<Binding> winners, boolean chordDriven) {
    }

    private static final Map<InputConstants.Key, List<Binding>> singles = new HashMap<>();
    private static final List<Binding> chords = new ArrayList<>();
    static boolean indexStale = true;
    private static int indexedSize = -1;

    private static final List<KeyStroke> pending = new ArrayList<>();
    private static long lastStrokeTime;
    private static @Nullable Resolution current;
    public static boolean recording;

    private static final Set<InputConstants.Key> held = new HashSet<>();
    private static final Map<InputConstants.Key, List<Trigger>> triggers = new HashMap<>();
    private static final Map<KeyMapping, Integer> activeCount = new IdentityHashMap<>();
    private static final Map<InputConstants.Key, List<KeyMapping>> clickTargets = new HashMap<>();

    private static void ensureIndex() {
        Collection<KeyMapping> all = BindingManager.allMappings();
        if (!indexStale && indexedSize == all.size()) {
            return;
        }
        singles.clear();
        chords.clear();
        for (KeyMapping mapping : List.copyOf(all)) {
            for (KeySequence sequence : BindingManager.get().getBindings(mapping)) {
                Binding binding = new Binding(mapping, sequence);
                if (sequence.isChord()) {
                    chords.add(binding);
                } else {
                    singles.computeIfAbsent(sequence.first().key(), k -> new ArrayList<>()).add(binding);
                }
            }
        }
        indexStale = false;
        indexedSize = all.size();
    }

    public static void onRawInput(InputConstants.Key key, int action, boolean trackChords) {
        current = null;
        if (action != InputConstants.PRESS || key.equals(InputConstants.UNKNOWN)) {
            return;
        }
        ensureIndex();
        KeyStroke stroke = new KeyStroke(key, heldModifierMask());
        current = trackChords && !recording ? advanceChord(stroke) : new Resolution(key, resolveSingles(stroke, false, true), false);
    }

    private static Resolution advanceChord(KeyStroke stroke) {
        expireChord();
        boolean inChord = !pending.isEmpty();
        List<KeyStroke> candidate = new ArrayList<>(pending);
        candidate.add(stroke);
        List<Binding> matching = chordsStartingWith(candidate);
        if (matching.isEmpty()) {
            if (Modifier.ofKey(stroke.key()) != null) {
                return new Resolution(stroke.key(), resolveSingles(stroke, inChord, true), inChord);
            }
            candidate = List.of(stroke);
            matching = chordsStartingWith(candidate);
        }
        pending.clear();
        int length = candidate.size();
        List<Binding> completed = matching.stream().filter(binding -> binding.sequence().length() == length).toList();
        if (!completed.isEmpty()) {
            return new Resolution(stroke.key(), completed, true);
        }
        if (matching.isEmpty()) {
            return new Resolution(stroke.key(), resolveSingles(stroke, false, true), false);
        }
        pending.addAll(candidate);
        lastStrokeTime = Util.getMillis();
        return new Resolution(stroke.key(), resolveSingles(stroke, true, true), true);
    }

    public static void expireChord() {
        if (!pending.isEmpty() && Util.getMillis() - lastStrokeTime > BindingManager.get().settings.chordTimeoutMs) {
            pending.clear();
        }
    }

    private static List<Binding> chordsStartingWith(List<KeyStroke> prefix) {
        return chords.stream().filter(binding -> binding.sequence().startsWith(prefix) && Platform.INSTANCE.isContextActive(binding.mapping())).toList();
    }

    private static List<Binding> resolveSingles(KeyStroke stroke, boolean exactOnly, boolean respectContext) {
        List<Binding> winners = new ArrayList<>();
        int best = -1;
        for (Binding binding : singles.getOrDefault(stroke.key(), List.of())) {
            KeyStroke bound = binding.sequence().first();
            boolean matches = exactOnly ? bound.equals(stroke) : bound.matchesLoosely(stroke.key(), stroke.modifierMask());
            if (!matches || respectContext && !Platform.INSTANCE.isContextActive(binding.mapping())) {
                continue;
            }
            if (bound.specificity() > best) {
                best = bound.specificity();
                winners.clear();
            }
            if (bound.specificity() == best) {
                winners.add(binding);
            }
        }
        return winners;
    }

    private static List<Binding> resolve(InputConstants.Key key, boolean respectContext) {
        ensureIndex();
        return resolveSingles(new KeyStroke(key, heldModifierMask()), false, respectContext);
    }

    private static List<Binding> resolutionFor(InputConstants.Key key) {
        return current != null && current.key().equals(key) ? current.winners() : resolve(key, true);
    }

    public static boolean matches(KeyMapping mapping, InputConstants.Key key) {
        if (recording) {
            return false;
        }
        List<Binding> winners = current != null && current.key().equals(key) && current.chordDriven() ? current.winners() : resolve(key, false);
        return winners.stream().anyMatch(binding -> binding.mapping() == mapping);
    }

    public static void onSet(InputConstants.Key key, boolean down) {
        if (down) {
            if (!held.add(key)) {
                return;
            }
            List<Binding> winners = resolutionFor(key);
            for (Binding binding : winners) {
                activate(key, binding.mapping(), binding.sequence().last());
                BindingManager.get().fireTriggered(binding.mapping(), binding.sequence());
            }
            clickTargets.put(key, distinctMappings(winners));
        } else {
            held.remove(key);
            clickTargets.remove(key);
            List<Trigger> released = triggers.remove(key);
            if (released != null) {
                released.forEach(trigger -> deactivate(trigger.mapping()));
            }
            if (Modifier.ofKey(key) != null) {
                int modifiers = heldModifierMask();
                triggers.values().removeIf(list -> {
                    list.removeIf(trigger -> {
                        boolean missing = (trigger.stroke().modifierMask() & ~modifiers) != 0;
                        if (missing) {
                            deactivate(trigger.mapping());
                        }
                        return missing;
                    });
                    return list.isEmpty();
                });
            }
        }
    }

    public static void onClick(InputConstants.Key key) {
        List<KeyMapping> targets = clickTargets.get(key);
        for (KeyMapping mapping : targets != null ? targets : distinctMappings(resolutionFor(key))) {
            KeyMappingAccessor accessor = (KeyMappingAccessor) mapping;
            accessor.multikey$setClickCount(accessor.multikey$getClickCount() + 1);
        }
    }

    private static List<KeyMapping> distinctMappings(List<Binding> bindings) {
        return bindings.stream().map(Binding::mapping).distinct().toList();
    }

    public static void onSetAll() {
        clearHeldState();
        ensureIndex();
        Window window = Minecraft.getInstance().getWindow();
        int modifiers = heldModifierMask();
        Set<KeyMapping> keyboardBound = Collections.newSetFromMap(new IdentityHashMap<>());
        singles.forEach((key, bindings) -> {
            if (key.getType() != InputConstants.Type.KEYSYM) {
                return;
            }
            bindings.forEach(binding -> keyboardBound.add(binding.mapping()));
            if (InputConstants.isKeyDown(window, key.getValue())) {
                for (Binding binding : resolveSingles(new KeyStroke(key, modifiers), false, true)) {
                    if (!needsToggle(binding.mapping())) {
                        held.add(key);
                        activate(key, binding.mapping(), binding.sequence().first());
                    }
                }
            }
        });
        for (KeyMapping mapping : keyboardBound) {
            if (!needsToggle(mapping) && !activeCount.containsKey(mapping)) {
                mapping.setDown(false);
            }
        }
    }

    private static boolean needsToggle(KeyMapping mapping) {
        return mapping instanceof ToggleKeyMappingAccessor toggle && toggle.multikey$getNeedsToggle().getAsBoolean();
    }

    static void reset() {
        pending.clear();
        current = null;
        activeCount.keySet().forEach(mapping -> mapping.setDown(false));
        clearHeldState();
    }

    public static List<KeyStroke> pendingChord() {
        return List.copyOf(pending);
    }

    public static List<Binding> pendingContinuations() {
        return pending.isEmpty() ? List.of() : chordsStartingWith(pending).stream().filter(binding -> binding.sequence().length() > pending.size()).toList();
    }

    private static void activate(InputConstants.Key key, KeyMapping mapping, KeyStroke stroke) {
        triggers.computeIfAbsent(key, k -> new ArrayList<>()).add(new Trigger(mapping, stroke));
        if (activeCount.merge(mapping, 1, Integer::sum) == 1) {
            mapping.setDown(true);
        }
    }

    private static void deactivate(KeyMapping mapping) {
        if (activeCount.containsKey(mapping) && activeCount.computeIfPresent(mapping, (m, count) -> count > 1 ? count - 1 : null) == null) {
            mapping.setDown(false);
        }
    }

    public static void clearHeldState() {
        held.clear();
        triggers.clear();
        activeCount.clear();
        clickTargets.clear();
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
