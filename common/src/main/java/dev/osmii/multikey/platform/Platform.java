package dev.osmii.multikey.platform;

import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.api.Modifier;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;
import java.util.concurrent.Callable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.InputQuirks;

public interface Platform {
    Platform INSTANCE = ServiceLoader.load(Platform.class, Platform.class.getClassLoader()).findFirst().orElseThrow();

    Path configDir();

    List<Callable<InputStream>> findModResources(String path);

    default boolean isContextActive(KeyMapping mapping) {
        return true;
    }

    default boolean contextsConflict(KeyMapping a, KeyMapping b) {
        return true;
    }

    default int nativeModifierMask(KeyMapping mapping) {
        return 0;
    }

    default int defaultModifierMask(KeyMapping mapping) {
        return 0;
    }

    default void setNativeKey(KeyMapping mapping, InputConstants.Key key) {
        mapping.setKey(key);
    }

    static int modifierMask(String keyModifierName) {
        return switch (keyModifierName) {
            case "CONTROL" -> Modifier.CTRL.glfwMask();
            case "CONTROL_OR_COMMAND" -> (InputQuirks.REPLACE_CTRL_KEY_WITH_CMD_KEY ? Modifier.SUPER : Modifier.CTRL).glfwMask();
            case "SHIFT" -> Modifier.SHIFT.glfwMask();
            case "ALT" -> Modifier.ALT.glfwMask();
            default -> 0;
        };
    }
}
