package dev.osmii.multikey.api;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;

public record KeySequence(List<KeyStroke> strokes) {
    public static final int MAX_LENGTH = 8;

    public KeySequence {
        if (strokes.isEmpty() || strokes.size() > MAX_LENGTH) {
            throw new IllegalArgumentException("A key sequence needs 1 to " + MAX_LENGTH + " strokes");
        }
        strokes = List.copyOf(strokes);
    }

    public static KeySequence of(KeyStroke... strokes) {
        return new KeySequence(List.of(strokes));
    }

    public static KeySequence of(List<KeyStroke> strokes) {
        return new KeySequence(strokes);
    }

    public static KeySequence parse(String text) {
        return new KeySequence(Arrays.stream(text.trim().split("\\s+")).filter(s -> !s.isEmpty()).map(KeyStroke::parse).toList());
    }

    public static Optional<KeySequence> tryParse(String text) {
        try {
            return Optional.of(parse(text));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public int length() {
        return this.strokes.size();
    }

    public boolean isChord() {
        return this.strokes.size() > 1;
    }

    public KeyStroke first() {
        return this.strokes.getFirst();
    }

    public KeyStroke last() {
        return this.strokes.getLast();
    }

    public boolean startsWith(List<KeyStroke> prefix) {
        return prefix.size() <= this.strokes.size() && this.strokes.subList(0, prefix.size()).equals(prefix);
    }

    public boolean startsWith(KeySequence prefix) {
        return this.startsWith(prefix.strokes);
    }

    public String serialize() {
        return this.strokes.stream().map(KeyStroke::serialize).collect(Collectors.joining(" "));
    }

    public MutableComponent getDisplayName() {
        return displayName(this.strokes);
    }

    public static MutableComponent displayName(List<KeyStroke> strokes) {
        return ComponentUtils.formatList(strokes, Component.literal(" → "), KeyStroke::getDisplayName);
    }

    @Override
    public String toString() {
        return this.serialize();
    }
}
