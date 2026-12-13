package dev.osmii.multikey.api;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Objects;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A single key press with an optional set of held modifiers, e.g. {@code Q}, {@code Ctrl+Q} or {@code Shift+Mouse 4}.
 * <p>
 * Serialized form: modifiers followed by the vanilla key name, joined with {@code +}, for example
 * {@code ctrl+shift+key.keyboard.k} or {@code key.mouse.left}. Immutable.
 */
public final class KeyStroke {
    private final InputConstants.Key key;
    private final int modifierMask;

    private KeyStroke(InputConstants.Key key, int modifierMask) {
        this.key = Objects.requireNonNull(key, "key");
        // A modifier key never requires itself, e.g. "Left Control" rather than "Ctrl+Left Control".
        Modifier self = Modifier.ofKey(key);
        this.modifierMask = Modifier.maskFromGlfw(modifierMask) & (self == null ? -1 : ~self.glfwMask());
    }

    public static KeyStroke of(InputConstants.Key key, Modifier... modifiers) {
        return new KeyStroke(key, Modifier.mask(java.util.Arrays.asList(modifiers)));
    }

    public static KeyStroke of(InputConstants.Key key, Set<Modifier> modifiers) {
        return new KeyStroke(key, Modifier.mask(modifiers));
    }

    /** @param modifierMask GLFW modifier bits ({@code GLFW_MOD_CONTROL} etc.); other bits are ignored. */
    public static KeyStroke ofMask(InputConstants.Key key, int modifierMask) {
        return new KeyStroke(key, modifierMask);
    }

    /** Convenience for a keyboard key by GLFW key code, e.g. {@code KeyStroke.keyboard(GLFW.GLFW_KEY_Q, Modifier.CTRL)}. */
    public static KeyStroke keyboard(int glfwKey, Modifier... modifiers) {
        return of(InputConstants.Type.KEYSYM.getOrCreate(glfwKey), modifiers);
    }

    /** Convenience for a mouse button (0 = left, 1 = right, 2 = middle, ...). */
    public static KeyStroke mouse(int button, Modifier... modifiers) {
        return of(InputConstants.Type.MOUSE.getOrCreate(button), modifiers);
    }

    /**
     * Parses the serialized form.
     *
     * @throws IllegalArgumentException if the string is malformed
     */
    public static KeyStroke parse(String text) {
        String[] parts = text.trim().split("\\+");
        if (parts.length == 0 || parts[parts.length - 1].isBlank()) {
            throw new IllegalArgumentException("Empty key stroke: '" + text + "'");
        }
        int mask = 0;
        for (int i = 0; i < parts.length - 1; i++) {
            Modifier modifier = Modifier.byId(parts[i].trim().toLowerCase(java.util.Locale.ROOT));
            if (modifier == null) {
                throw new IllegalArgumentException("Unknown modifier '" + parts[i] + "' in '" + text + "'");
            }
            mask |= modifier.glfwMask();
        }
        InputConstants.Key key;
        try {
            key = InputConstants.getKey(parts[parts.length - 1].trim());
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Unknown key in '" + text + "'", e);
        }
        if (key.equals(InputConstants.UNKNOWN)) {
            throw new IllegalArgumentException("Key stroke cannot use the unknown key: '" + text + "'");
        }
        return new KeyStroke(key, mask);
    }

    public InputConstants.Key key() {
        return this.key;
    }

    /** The required modifiers as GLFW modifier bits. */
    public int modifierMask() {
        return this.modifierMask;
    }

    public Set<Modifier> modifiers() {
        return Modifier.fromMask(this.modifierMask);
    }

    public boolean hasModifiers() {
        return this.modifierMask != 0;
    }

    /** Number of required modifiers; used to pick the most specific binding when several match. */
    public int specificity() {
        return Integer.bitCount(this.modifierMask);
    }

    /** True if this stroke's key equals {@code key} and all of its modifiers are contained in {@code heldMask}. */
    public boolean matchesLoosely(InputConstants.Key key, int heldMask) {
        return this.key.equals(key) && (this.modifierMask & ~heldMask) == 0;
    }

    public String serialize() {
        StringBuilder builder = new StringBuilder();
        for (Modifier modifier : this.modifiers()) {
            builder.append(modifier.id()).append('+');
        }
        return builder.append(this.key.getName()).toString();
    }

    public MutableComponent getDisplayName() {
        MutableComponent component = Component.empty();
        for (Modifier modifier : this.modifiers()) {
            component.append(modifier.label()).append("+");
        }
        return component.append(this.key.getDisplayName());
    }

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof KeyStroke other && this.modifierMask == other.modifierMask && this.key.equals(other.key);
    }

    @Override
    public int hashCode() {
        return 31 * this.key.hashCode() + this.modifierMask;
    }

    @Override
    public String toString() {
        return this.serialize();
    }
}
