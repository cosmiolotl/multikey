package dev.osmii.multikey.neoforge;

import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.core.NativeKeys;
import dev.osmii.multikey.platform.Platform;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.settings.KeyModifier;

public final class NeoForgePlatform implements Platform {
    @Override
    public String loaderName() {
        return "NeoForge";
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
        ModList.get().forEachModFile(file -> {
            if (file.getContents().findFile(path).isPresent()) {
                result.add(() -> {
                    try {
                        return file.getContents().openFile(path);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
            }
        });
        return result;
    }
}
