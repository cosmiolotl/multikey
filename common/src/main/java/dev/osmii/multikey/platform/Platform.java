package dev.osmii.multikey.platform;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;

/** Loader specific functionality. Implemented once per mod loader and found via {@link ServiceLoader}. */
public interface Platform {
    Platform INSTANCE = ServiceLoader.load(Platform.class, Platform.class.getClassLoader())
        .findFirst()
        .orElseThrow(() -> new IllegalStateException("No MultiKey platform implementation found"));

    String loaderName();

    Path configDir();

    /** Whether the mapping's conflict context (NeoForge/Forge) is currently active. Always true on Fabric. */
    default boolean isContextActive(KeyMapping mapping) {
        return true;
    }

    /** Whether two mappings can be active at the same time, i.e. sharing a binding is a real conflict. */
    default boolean contextsConflict(KeyMapping a, KeyMapping b) {
        return true;
    }

    /** Modifier mask (GLFW bits) of the loader's own key modifier currently set on the mapping, if the loader has one. */
    default int nativeModifierMask(KeyMapping mapping) {
        return 0;
    }

    /** Modifier mask (GLFW bits) of the loader's own default key modifier of the mapping, if the loader has one. */
    default int defaultModifierMask(KeyMapping mapping) {
        return 0;
    }

    /** Sets the vanilla key of the mapping and clears any loader specific key modifier. */
    default void setNativeKey(KeyMapping mapping, InputConstants.Key key) {
        mapping.setKey(key);
    }

    /** Opens the given resource from every loaded mod that contains it. */
    List<Supplier<InputStream>> findModResources(String path);
}
