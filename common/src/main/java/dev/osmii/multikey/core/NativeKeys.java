package dev.osmii.multikey.core;

import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.api.KeySequence;
import dev.osmii.multikey.api.KeyStroke;
import dev.osmii.multikey.api.Modifier;
import java.util.List;
import net.minecraft.client.input.InputQuirks;

/** Translates the single key (plus optional NeoForge/Forge key modifier) that vanilla and the loaders store. */
public final class NativeKeys {
    private NativeKeys() {
    }

    /** The bindings equivalent to one native key: none if the key is unknown (unbound). */
    public static List<KeySequence> asBindings(InputConstants.Key key, int modifierMask) {
        return key.equals(InputConstants.UNKNOWN) ? List.of() : List.of(KeySequence.of(KeyStroke.ofMask(key, modifierMask)));
    }

    /**
     * The GLFW modifier mask of a NeoForge/Forge {@code KeyModifier}, by constant name, as written to options.txt.
     * {@code CONTROL_OR_COMMAND} (NeoForge) means Cmd on macOS.
     */
    public static int modifierMask(String keyModifierName) {
        return switch (keyModifierName) {
            case "CONTROL" -> Modifier.CTRL.glfwMask();
            case "CONTROL_OR_COMMAND" -> InputQuirks.REPLACE_CTRL_KEY_WITH_CMD_KEY ? Modifier.SUPER.glfwMask() : Modifier.CTRL.glfwMask();
            case "SHIFT" -> Modifier.SHIFT.glfwMask();
            case "ALT" -> Modifier.ALT.glfwMask();
            default -> 0;
        };
    }
}
