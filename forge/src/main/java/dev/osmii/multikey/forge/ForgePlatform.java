package dev.osmii.multikey.forge;

import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.core.NativeKeys;
import dev.osmii.multikey.platform.Platform;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.forgespi.language.IModFileInfo;

public final class ForgePlatform implements Platform {
    @Override
    public String loaderName() {
        return "Forge";
    }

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
        return NativeKeys.modifierMask(mapping.getKeyModifier().name());
    }

    @Override
    public int defaultModifierMask(KeyMapping mapping) {
        return NativeKeys.modifierMask(mapping.getDefaultKeyModifier().name());
    }

    @Override
    public void setNativeKey(KeyMapping mapping, InputConstants.Key key) {
        mapping.setKeyModifierAndCode(KeyModifier.NONE, key);
    }

    @Override
    public List<Supplier<InputStream>> findModResources(String path) {
        List<Supplier<InputStream>> result = new ArrayList<>();
        for (IModFileInfo info : ModList.get().getModFiles()) {
            Path file = info.getFile().findResource(path.split("/"));
            if (file != null && Files.isRegularFile(file)) {
                result.add(() -> {
                    try {
                        return Files.newInputStream(file);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
            }
        }
        return result;
    }
}
