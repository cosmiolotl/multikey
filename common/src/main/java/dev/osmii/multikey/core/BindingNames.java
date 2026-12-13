package dev.osmii.multikey.core;

import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.api.KeySequence;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Human readable names of a mapping's bindings, including the implied F3 of {@link DebugCombos}. */
public final class BindingNames {
    private BindingNames() {
    }

    /** All bindings of {@code mapping}, e.g. {@code Q, Ctrl+Q} or {@code F3 + C}. */
    public static MutableComponent all(KeyMapping mapping) {
        List<KeySequence> bindings = BindingManager.get().getBindings(mapping);
        if (bindings.isEmpty()) {
            return InputConstants.UNKNOWN.getDisplayName().copy();
        }
        MutableComponent component = Component.empty();
        for (int i = 0; i < bindings.size(); i++) {
            if (i > 0) {
                component.append(", ");
            }
            component.append(of(mapping, bindings.get(i)));
        }
        return component;
    }

    public static MutableComponent of(KeyMapping mapping, KeySequence sequence) {
        return prefix(mapping).append(sequence.getDisplayName());
    }

    /** {@code F3 + } for debug combos, otherwise empty. */
    public static MutableComponent prefix(KeyMapping mapping) {
        if (!DebugCombos.isCombo(mapping)) {
            return Component.empty();
        }
        KeyMapping modifier = DebugCombos.modifier();
        if (BindingManager.get().getBindings(modifier).isEmpty()) {
            return Component.empty();
        }
        return primary(modifier).copy().append(" + ");
    }

    /** The first binding without any prefix, as vanilla shows it for {@link KeyMapping#getTranslatedKeyMessage()}. */
    public static Component primary(KeyMapping mapping) {
        List<KeySequence> bindings = BindingManager.get().getBindings(mapping);
        return bindings.isEmpty() ? InputConstants.UNKNOWN.getDisplayName() : bindings.getFirst().getDisplayName();
    }
}
