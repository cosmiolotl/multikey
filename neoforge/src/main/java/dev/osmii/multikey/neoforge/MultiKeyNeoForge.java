package dev.osmii.multikey.neoforge;

import dev.osmii.multikey.core.BindingManager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

@Mod(value = "multikey", dist = Dist.CLIENT)
public final class MultiKeyNeoForge {
    public MultiKeyNeoForge(IEventBus modBus) {
        modBus.addListener(RegisterKeyMappingsEvent.class, event -> event.register(BindingManager.NEXT_PROFILE));
    }
}
