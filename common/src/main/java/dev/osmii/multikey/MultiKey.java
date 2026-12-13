package dev.osmii.multikey;

import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.core.BindingManager;
import dev.osmii.multikey.core.InputEngine;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MultiKey {
    public static final String MOD_ID = "multikey";
    public static final Logger LOG = LoggerFactory.getLogger("MultiKey");

    /** Switches to the next keybind profile. Unbound by default; registered by each loader entrypoint. */
    public static final KeyMapping NEXT_PROFILE = new KeyMapping(
        "key.multikey.next_profile", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC);

    private MultiKey() {
    }

    public static void onClientReady() {
        BindingManager.get().init();
    }

    public static void onClientTick() {
        if (!BindingManager.isReady()) {
            return;
        }
        InputEngine.get().tick();
        Minecraft minecraft = Minecraft.getInstance();
        while (NEXT_PROFILE.consumeClick()) {
            String name = BindingManager.get().cycleProfile();
            minecraft.gui.setOverlayMessage(Component.translatable("multikey.profile.switched", name), false);
        }
    }
}
