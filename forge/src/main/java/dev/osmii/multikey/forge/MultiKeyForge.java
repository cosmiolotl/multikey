package dev.osmii.multikey.forge;

import dev.osmii.multikey.core.BindingManager;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod("multikey")
public final class MultiKeyForge {
    public MultiKeyForge(FMLJavaModLoadingContext context) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            RegisterKeyMappingsEvent.BUS.addListener(event -> event.register(BindingManager.NEXT_PROFILE));
        }
    }
}
