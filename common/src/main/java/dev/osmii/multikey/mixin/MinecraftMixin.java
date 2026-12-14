package dev.osmii.multikey.mixin;

import dev.osmii.multikey.core.BindingManager;
import dev.osmii.multikey.core.InputEngine;
import dev.osmii.multikey.gui.MultiKeyScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void multikey$onInit(CallbackInfo ci) {
        BindingManager.get().init();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void multikey$onTick(CallbackInfo ci) {
        if (BindingManager.isReady()) {
            InputEngine.expireChord();
            while (BindingManager.NEXT_PROFILE.consumeClick()) {
                String name = BindingManager.get().cycleProfile();
                ((Minecraft) (Object) this).gui.setOverlayMessage(Component.translatable("multikey.profile.switched", name), false);
            }
        }
    }

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen multikey$replaceKeyBindsScreen(Screen screen) {
        if (screen != null && screen.getClass() == KeyBindsScreen.class) {
            return new MultiKeyScreen(((OptionsSubScreenAccessor) screen).multikey$getLastScreen(), ((Minecraft) (Object) this).options);
        }
        return screen;
    }
}
