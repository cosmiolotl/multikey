package dev.osmii.multikey.api;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public record KeyStroke(InputConstants.Key key, int modifierMask) {
    public KeyStroke {
        Modifier self = Modifier.ofKey(key);
        modifierMask = Modifier.maskFromGlfw(modifierMask) & (self == null ? -1 : ~self.glfwMask());
    }

    public static KeyStroke of(InputConstants.Key key, Modifier... modifiers) {
        return new KeyStroke(key, Modifier.mask(List.of(modifiers)));
    }

    public static KeyStroke of(InputConstants.Key key, Set<Modifier> modifiers) {
        return new KeyStroke(key, Modifier.mask(modifiers));
    }

    public static KeyStroke ofMask(InputConstants.Key key, int modifierMask) {
        return new KeyStroke(key, modifierMask);
    }

    public static KeyStroke keyboard(int glfwKey, Modifier... modifiers) {
        return of(InputConstants.Type.KEYSYM.getOrCreate(glfwKey), modifiers);
    }

    public static KeyStroke mouse(int button, Modifier... modifiers) {
        return of(InputConstants.Type.MOUSE.getOrCreate(button), modifiers);
    }

    public static KeyStroke parse(String text) {
        String[] parts = text.trim().split("\\+");
        int mask = 0;
        for (int i = 0; i < parts.length - 1; i++) {
            Modifier modifier = Modifier.byId(parts[i].trim().toLowerCase(Locale.ROOT));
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

    public Set<Modifier> modifiers() {
        return Modifier.fromMask(this.modifierMask);
    }

    public boolean hasModifiers() {
        return this.modifierMask != 0;
    }

    public int specificity() {
        return Integer.bitCount(this.modifierMask);
    }

    public boolean matchesLoosely(InputConstants.Key key, int heldMask) {
        return this.key.equals(key) && (this.modifierMask & ~heldMask) == 0;
    }

    public String serialize() {
        StringBuilder builder = new StringBuilder();
        this.modifiers().forEach(modifier -> builder.append(modifier.id()).append('+'));
        return builder.append(this.key.getName()).toString();
    }

    public MutableComponent getDisplayName() {
        MutableComponent component = Component.empty();
        this.modifiers().forEach(modifier -> component.append(modifier.label()).append("+"));
        return component.append(this.key.getDisplayName());
    }

    @Override
    public String toString() {
        return this.serialize();
    }
}
