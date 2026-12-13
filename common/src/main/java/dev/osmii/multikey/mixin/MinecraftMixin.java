package dev.osmii.multikey.mixin;

import dev.osmii.multikey.MultiKey;
import dev.osmii.multikey.gui.MultiKeyScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void multikey$onInit(CallbackInfo ci) {
        MultiKey.onClientReady();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void multikey$onTick(CallbackInfo ci) {
        MultiKey.onClientTick();
    }

    /** Replaces the vanilla Key Binds screen, wherever it is opened from, with MultiKey's. */
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen multikey$replaceKeyBindsScreen(Screen screen) {
        if (screen != null && screen.getClass() == KeyBindsScreen.class) {
            Minecraft minecraft = (Minecraft) (Object) this;
            return new MultiKeyScreen(((OptionsSubScreenAccessor) screen).multikey$getLastScreen(), minecraft.options);
        }
        return screen;
    }
}
