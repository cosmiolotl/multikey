package dev.osmii.multikey.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.core.BindingManager;
import dev.osmii.multikey.core.InputEngine;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "keyPress", at = @At("HEAD"))
    private void multikey$onKeyPress(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (BindingManager.isReady() && window == this.minecraft.getWindow().handle()) {
            boolean typing = this.minecraft.screen != null && this.minecraft.screen.getFocused() instanceof EditBox box && box.canConsumeInput();
            InputEngine.onRawInput(InputConstants.getKey(event), action, !typing);
        }
    }
}
