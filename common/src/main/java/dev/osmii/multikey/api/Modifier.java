package dev.osmii.multikey.api;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

public enum Modifier {
    CTRL(InputConstants.MOD_CONTROL, InputConstants.KEY_LCONTROL, InputConstants.KEY_RCONTROL),
    SHIFT(InputConstants.MOD_SHIFT, InputConstants.KEY_LSHIFT, InputConstants.KEY_RSHIFT),
    ALT(InputConstants.MOD_ALT, InputConstants.KEY_LALT, InputConstants.KEY_RALT),
    SUPER(InputConstants.MOD_SUPER, InputConstants.KEY_LSUPER, InputConstants.KEY_RSUPER);

    private final int glfwMask;
    private final int leftKey;
    private final int rightKey;

    Modifier(int glfwMask, int leftKey, int rightKey) {
        this.glfwMask = glfwMask;
        this.leftKey = leftKey;
        this.rightKey = rightKey;
    }

    public int glfwMask() {
        return this.glfwMask;
    }

    public int leftKey() {
        return this.leftKey;
    }

    public int rightKey() {
        return this.rightKey;
    }

    public String id() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    public String label() {
        boolean mac = Util.getPlatform() == Util.OS.OSX;
        return switch (this) {
            case CTRL -> "Ctrl";
            case SHIFT -> "Shift";
            case ALT -> mac ? "Opt" : "Alt";
            case SUPER -> mac ? "Cmd" : Util.getPlatform() == Util.OS.WINDOWS ? "Win" : "Super";
        };
    }

    public static @Nullable Modifier ofKey(InputConstants.Key key) {
        if (key.getType() == InputConstants.Type.KEYSYM) {
            for (Modifier modifier : values()) {
                if (modifier.leftKey == key.getValue() || modifier.rightKey == key.getValue()) {
                    return modifier;
                }
            }
        }
        return null;
    }

    public static @Nullable Modifier byId(String id) {
        return switch (id) {
            case "ctrl", "control" -> CTRL;
            case "shift" -> SHIFT;
            case "alt", "opt", "option" -> ALT;
            case "super", "cmd", "command", "win", "meta" -> SUPER;
            default -> null;
        };
    }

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
        for (Modifier modifier : values()) {
            if ((mask & modifier.glfwMask) != 0) {
                set.add(modifier);
            }
        }
        return Collections.unmodifiableSet(set);
    }
}
