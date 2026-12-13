package dev.osmii.multikey.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * One complete binding for a control: a single {@link KeyStroke} ({@code Ctrl+Q}) or a chord of several strokes
 * pressed one after another ({@code Ctrl+K Ctrl+D}).
 * <p>
 * Serialized form: the strokes' serialized forms separated by single spaces. Immutable.
 */
public final class KeySequence {
    /** The maximum number of strokes in a chord. */
    public static final int MAX_LENGTH = 8;

    private final List<KeyStroke> strokes;

    private KeySequence(List<KeyStroke> strokes) {
        if (strokes.isEmpty()) {
            throw new IllegalArgumentException("A key sequence needs at least one stroke");
        }
        if (strokes.size() > MAX_LENGTH) {
            throw new IllegalArgumentException("A key sequence can have at most " + MAX_LENGTH + " strokes");
        }
        this.strokes = List.copyOf(strokes);
    }

    public static KeySequence of(KeyStroke... strokes) {
        return new KeySequence(List.of(strokes));
    }

    public static KeySequence of(List<KeyStroke> strokes) {
        return new KeySequence(strokes);
    }

    /** @throws IllegalArgumentException if the string is malformed */
    public static KeySequence parse(String text) {
        List<KeyStroke> strokes = new ArrayList<>();
        for (String part : text.trim().split("\\s+")) {
            if (!part.isEmpty()) {
                strokes.add(KeyStroke.parse(part));
            }
        }
        return new KeySequence(strokes);
    }

    public static Optional<KeySequence> tryParse(String text) {
        try {
            return Optional.of(parse(text));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public List<KeyStroke> strokes() {
        return this.strokes;
    }

    public int length() {
        return this.strokes.size();
    }

    /** True for chords, i.e. sequences of two or more strokes. */
    public boolean isChord() {
        return this.strokes.size() > 1;
    }

    public KeyStroke first() {
        return this.strokes.getFirst();
    }

    public KeyStroke last() {
        return this.strokes.getLast();
    }

    /** True if {@code prefix} is a (not necessarily proper) prefix of this sequence. */
    public boolean startsWith(List<KeyStroke> prefix) {
        return prefix.size() <= this.strokes.size() && this.strokes.subList(0, prefix.size()).equals(prefix);
    }

    public boolean startsWith(KeySequence prefix) {
        return this.startsWith(prefix.strokes);
    }

    public String serialize() {
        StringBuilder builder = new StringBuilder();
        for (KeyStroke stroke : this.strokes) {
            if (!builder.isEmpty()) {
                builder.append(' ');
            }
            builder.append(stroke.serialize());
        }
        return builder.toString();
    }

    /** Human readable form, e.g. {@code Ctrl+K → Ctrl+D}. */
    public MutableComponent getDisplayName() {
        return displayName(this.strokes);
    }

    public static MutableComponent displayName(List<KeyStroke> strokes) {
        MutableComponent component = Component.empty();
        for (int i = 0; i < strokes.size(); i++) {
            if (i > 0) {
                component.append(" → ");
            }
            component.append(strokes.get(i).getDisplayName());
        }
        return component;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof KeySequence other && this.strokes.equals(other.strokes);
    }

    @Override
    public int hashCode() {
        return this.strokes.hashCode();
    }

    @Override
    public String toString() {
        return this.serialize();
    }
}
