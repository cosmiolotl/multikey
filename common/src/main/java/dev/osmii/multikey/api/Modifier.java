package dev.osmii.multikey.api;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/**
 * A modifier key that can be combined with another key to form a {@link KeyStroke}, e.g. the {@code Ctrl} in
 * {@code Ctrl+Q}. Left and right variants of a modifier are treated as the same modifier.
 */
public enum Modifier {
    CTRL(InputConstants.MOD_CONTROL, InputConstants.KEY_LCONTROL, InputConstants.KEY_RCONTROL),
    SHIFT(InputConstants.MOD_SHIFT, InputConstants.KEY_LSHIFT, InputConstants.KEY_RSHIFT),
    ALT(InputConstants.MOD_ALT, InputConstants.KEY_LALT, InputConstants.KEY_RALT),
    SUPER(InputConstants.MOD_SUPER, InputConstants.KEY_LSUPER, InputConstants.KEY_RSUPER);

    private static final Modifier[] VALUES = values();

    private final int glfwMask;
    private final int leftKey;
    private final int rightKey;

    Modifier(int glfwMask, int leftKey, int rightKey) {
        this.glfwMask = glfwMask;
        this.leftKey = leftKey;
        this.rightKey = rightKey;
    }

    /** The GLFW modifier bit ({@code GLFW_MOD_*}) for this modifier. */
    public int glfwMask() {
        return this.glfwMask;
    }

    /** The GLFW key codes of the left and right physical keys for this modifier. */
    public int leftKey() {
        return this.leftKey;
    }

    public int rightKey() {
        return this.rightKey;
    }

    /** Lowercase identifier used in the serialized form, e.g. {@code ctrl}. */
    public String id() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    /** Short, platform-appropriate label, e.g. {@code Ctrl}, {@code Cmd}, {@code Opt}. */
    public String label() {
        boolean mac = Util.getPlatform() == Util.OS.OSX;
        return switch (this) {
            case CTRL -> "Ctrl";
            case SHIFT -> "Shift";
            case ALT -> mac ? "Opt" : "Alt";
            case SUPER -> mac ? "Cmd" : Util.getPlatform() == Util.OS.WINDOWS ? "Win" : "Super";
        };
    }

    /** Returns the modifier that the given physical key is, or {@code null} if it is not a modifier key. */
    public static @Nullable Modifier ofKey(InputConstants.Key key) {
        if (key.getType() != InputConstants.Type.KEYSYM) {
            return null;
        }
        int code = key.getValue();
        for (Modifier modifier : VALUES) {
            if (modifier.leftKey == code || modifier.rightKey == code) {
                return modifier;
            }
        }
        return null;
    }

    public static @Nullable Modifier byId(String id) {
        for (Modifier modifier : VALUES) {
            if (modifier.id().equals(id)) {
                return modifier;
            }
        }
        return switch (id) {
            case "control" -> CTRL;
            case "cmd", "command", "win", "meta" -> SUPER;
            case "opt", "option" -> ALT;
            default -> null;
        };
    }

    /** Converts a GLFW modifier bit field into a modifier mask as used by {@link KeyStroke#modifierMask()}. */
    public static int maskFromGlfw(int glfwMods) {
        return glfwMods & (InputConstants.MOD_CONTROL | InputConstants.MOD_SHIFT | InputConstants.MOD_ALT | InputConstants.MOD_SUPER);
    }

    public static int mask(Iterable<Modifier> modifiers) {
        int mask = 0;
        for (Modifier modifier : modifiers) {
            mask |= modifier.glfwMask;
        }
        return mask;
    }

    public static Set<Modifier> fromMask(int mask) {
        EnumSet<Modifier> set = EnumSet.noneOf(Modifier.class);
        for (Modifier modifier : VALUES) {
            if ((mask & modifier.glfwMask) != 0) {
                set.add(modifier);
            }
        }
        return Collections.unmodifiableSet(set);
    }
}
