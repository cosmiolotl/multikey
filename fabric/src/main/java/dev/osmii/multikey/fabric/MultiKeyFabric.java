package dev.osmii.multikey.fabric;

import dev.osmii.multikey.MultiKey;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;

public final class MultiKeyFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(MultiKey.NEXT_PROFILE);
    }
}
