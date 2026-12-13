package dev.osmii.multikey.gui;

import dev.osmii.multikey.api.KeySequence;
import dev.osmii.multikey.core.BindingManager;
import dev.osmii.multikey.core.Conflicts;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;

public enum BindingFilter {
    ALL,
    CONFLICTS,
    CHANGED,
    UNBOUND,
    ADVANCED;

    public Component label() {
        return Component.translatable("multikey.filter." + this.name().toLowerCase(Locale.ROOT));
    }

    public boolean test(KeyMapping mapping, Conflicts conflicts) {
        BindingManager manager = BindingManager.get();
        List<KeySequence> bindings = manager.getBindings(mapping);
        return switch (this) {
            case ALL -> true;
            case CONFLICTS -> conflicts.has(mapping);
            case CHANGED -> !manager.isDefault(mapping);
            case UNBOUND -> bindings.isEmpty();
            case ADVANCED -> bindings.size() > 1 || bindings.stream().anyMatch(s -> s.isChord() || s.first().hasModifiers());
        };
    }
}
