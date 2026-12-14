package dev.osmii.multikey.forge;

import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.platform.Platform;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;

public final class ForgePlatform implements Platform {
    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public boolean isContextActive(KeyMapping mapping) {
        return mapping.getKeyConflictContext().isActive();
    }

    @Override
    public boolean contextsConflict(KeyMapping a, KeyMapping b) {
        return a.getKeyConflictContext().conflicts(b.getKeyConflictContext()) || b.getKeyConflictContext().conflicts(a.getKeyConflictContext());
    }

    @Override
    public int nativeModifierMask(KeyMapping mapping) {
        return Platform.modifierMask(mapping.getKeyModifier().name());
    }

    @Override
    public int defaultModifierMask(KeyMapping mapping) {
        return Platform.modifierMask(mapping.getDefaultKeyModifier().name());
    }

    @Override
    public void setNativeKey(KeyMapping mapping, InputConstants.Key key) {
        mapping.setKeyModifierAndCode(KeyModifier.NONE, key);
    }

    @Override
    public List<Callable<InputStream>> findModResources(String path) {
        return ModList.get().getModFiles().stream()
            .map(info -> info.getFile().findResource(path.split("/")))
            .filter(file -> file != null && Files.isRegularFile(file))
            .<Callable<InputStream>>map(file -> () -> Files.newInputStream(file))
            .toList();
    }
}
