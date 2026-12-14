package dev.osmii.multikey.fabric;

import dev.osmii.multikey.core.BindingManager;
import dev.osmii.multikey.platform.Platform;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;

public final class MultiKeyFabric implements ClientModInitializer, Platform {
    @Override
    public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(BindingManager.NEXT_PROFILE);
    }

    @Override
    public Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public List<Callable<InputStream>> findModResources(String path) {
        return FabricLoader.getInstance().getAllMods().stream()
            .flatMap(mod -> mod.findPath(path).stream())
            .filter(Files::isRegularFile)
            .<Callable<InputStream>>map(file -> () -> Files.newInputStream(file))
            .toList();
    }
}
