package dev.osmii.multikey.core;

import dev.osmii.multikey.api.KeySequence;
import net.minecraft.client.KeyMapping;

/** One binding of one mapping. A mapping with several bindings appears once per binding. */
public record Binding(KeyMapping mapping, KeySequence sequence) {
}
