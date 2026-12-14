package dev.osmii.multikey.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
    @Accessor("ALL")
    static Map<String, KeyMapping> multikey$getAll() {
        throw new AssertionError();
    }

    @Accessor("key")
    InputConstants.Key multikey$getKey();

    @Accessor("clickCount")
    int multikey$getClickCount();

    @Accessor("clickCount")
    void multikey$setClickCount(int clickCount);
}
