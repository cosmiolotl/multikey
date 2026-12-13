package dev.osmii.multikey.core;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;

/** Duck interface implemented on {@link KeyMapping} by MultiKey's mixin. Internal. */
public interface KeyMappingAccess {
    /** The vanilla key field (MultiKey mirrors the primary binding's key into it for compatibility). */
    InputConstants.Key multikey$getVanillaKey();

    /** Increments the click counter, as vanilla's {@code KeyMapping.click} does. */
    void multikey$click();

    static KeyMappingAccess of(KeyMapping mapping) {
        return (KeyMappingAccess) mapping;
    }
}
