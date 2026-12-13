package dev.osmii.multikey.core;

import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.api.KeySequence;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Vanilla's F3 debug combos (F3 + C, F3 + B, ...). Vanilla only checks them while the debug modifier
 * ({@code key.debug.modifier}, F3 by default) is held, so their bindings implicitly start with it.
 */
public final class DebugCombos {
    private DebugCombos() {
    }

    public static boolean isCombo(KeyMapping mapping) {
        return mapping.getCategory() == KeyMapping.Category.DEBUG
            && !mapping.getName().equals("key.debug.overlay") && mapping != modifier();
    }

    public static KeyMapping modifier() {
        return Minecraft.getInstance().options.keyDebugModifier;
    }

    /**
     * Whether the bindings of the two mappings can collide at all: combos only collide with each other. Debug Crash is
     * held for ten seconds and shares F3 + C with Copy Location on purpose.
     */
    static boolean mayCollide(KeyMapping a, KeyMapping b) {
        if (isCrash(a) || isCrash(b)) {
            return false;
        }
        return isCombo(a) == isCombo(b);
    }

    /** While recording a combo, pressing F3 itself is expected and not part of the binding. */
    public static boolean isImpliedKey(KeyMapping mapping, InputConstants.Key key) {
        if (!isCombo(mapping)) {
            return false;
        }
        for (KeySequence sequence : BindingManager.get().getBindings(modifier())) {
            if (!sequence.isChord() && !sequence.first().hasModifiers() && sequence.first().key().equals(key)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCrash(KeyMapping mapping) {
        return mapping.getName().equals("key.debug.crash");
    }
}
