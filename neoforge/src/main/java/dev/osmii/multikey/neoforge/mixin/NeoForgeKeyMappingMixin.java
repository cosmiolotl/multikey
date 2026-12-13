package dev.osmii.multikey.neoforge.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.core.BindingManager;
import dev.osmii.multikey.core.InputEngine;
import dev.osmii.multikey.core.NativeKeys;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.extensions.IKeyMappingExtension;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyMapping.class)
public abstract class NeoForgeKeyMappingMixin implements IKeyMappingExtension {
    /** Screens use this to check keys; answer it from all of the mapping's bindings, including modifiers. */
    @Override
    public boolean isActiveAndMatches(InputConstants.Key keyCode) {
        if (keyCode.equals(InputConstants.UNKNOWN) || !this.getKeyConflictContext().isActive()) {
            return false;
        }
        if (!BindingManager.isReady()) {
            return keyCode.equals(this.getKey()) && this.getKeyModifier().isActive(this.getKeyConflictContext());
        }
        return InputEngine.get().matches((KeyMapping) (Object) this, keyCode);
    }

    @Inject(method = "setKeyModifierAndCode", at = @At("TAIL"))
    private void multikey$onRebind(KeyModifier keyModifier, InputConstants.Key keyCode, CallbackInfo ci) {
        if (BindingManager.isReady()) {
            BindingManager.get().onExternalRebind((KeyMapping) (Object) this, keyCode, NativeKeys.modifierMask(keyModifier.name()));
        }
    }
}
