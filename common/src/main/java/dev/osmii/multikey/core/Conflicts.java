package dev.osmii.multikey.core;

import dev.osmii.multikey.api.KeySequence;
import dev.osmii.multikey.api.KeyStroke;
import dev.osmii.multikey.platform.Platform;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;

/**
 * Finds bindings that collide. Two bindings of different mappings conflict when they are identical, or when one is a
 * prefix of the other (e.g. {@code Ctrl+K} and {@code Ctrl+K Ctrl+D}), as long as both mappings can be active at the
 * same time.
 */
public final class Conflicts {
    private final Map<KeyMapping, Set<KeyMapping>> conflicts = new IdentityHashMap<>();

    private Conflicts() {
    }

    public static Conflicts compute(Iterable<KeyMapping> mappings) {
        BindingManager manager = BindingManager.get();
        Map<KeyStroke, List<Binding>> byFirstStroke = new HashMap<>();
        for (KeyMapping mapping : mappings) {
            for (KeySequence sequence : manager.getBindings(mapping)) {
                byFirstStroke.computeIfAbsent(sequence.first(), k -> new ArrayList<>()).add(new Binding(mapping, sequence));
            }
        }
        Conflicts result = new Conflicts();
        for (List<Binding> group : byFirstStroke.values()) {
            for (int i = 0; i < group.size(); i++) {
                for (int j = i + 1; j < group.size(); j++) {
                    Binding a = group.get(i);
                    Binding b = group.get(j);
                    if (a.mapping() != b.mapping() && sequencesCollide(a.sequence(), b.sequence()) && canCoexist(a.mapping(), b.mapping())) {
                        result.conflicts.computeIfAbsent(a.mapping(), k -> new LinkedHashSet<>()).add(b.mapping());
                        result.conflicts.computeIfAbsent(b.mapping(), k -> new LinkedHashSet<>()).add(a.mapping());
                    }
                }
            }
        }
        return result;
    }

    private static boolean canCoexist(KeyMapping a, KeyMapping b) {
        return DebugCombos.mayCollide(a, b) && Platform.INSTANCE.contextsConflict(a, b);
    }

    private static boolean sequencesCollide(KeySequence a, KeySequence b) {
        return a.startsWith(b) || b.startsWith(a);
    }

    public static boolean collide(KeyMapping a, KeyMapping b) {
        if (a == b || !canCoexist(a, b)) {
            return false;
        }
        BindingManager manager = BindingManager.get();
        for (KeySequence first : manager.getBindings(a)) {
            for (KeySequence second : manager.getBindings(b)) {
                if (sequencesCollide(first, second)) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean has(KeyMapping mapping) {
        return this.conflicts.containsKey(mapping);
    }

    public List<KeyMapping> collidingWith(KeyMapping mapping, KeySequence sequence) {
        BindingManager manager = BindingManager.get();
        List<KeyMapping> result = new ArrayList<>();
        for (KeyMapping other : this.conflicts.getOrDefault(mapping, Set.of())) {
            for (KeySequence otherSequence : manager.getBindings(other)) {
                if (sequencesCollide(sequence, otherSequence)) {
                    result.add(other);
                    break;
                }
            }
        }
        return result;
    }
}
