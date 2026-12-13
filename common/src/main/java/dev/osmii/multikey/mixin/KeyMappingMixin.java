package dev.osmii.multikey.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.core.BindingManager;
import dev.osmii.multikey.core.BindingNames;
import dev.osmii.multikey.core.Conflicts;
import dev.osmii.multikey.core.InputEngine;
import dev.osmii.multikey.core.KeyMappingAccess;
import dev.osmii.multikey.platform.Platform;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Routes vanilla's key dispatch through {@link InputEngine} and answers the query methods from MultiKey's bindings,
 * so code that only knows about vanilla {@link KeyMapping}s keeps working.
 */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin implements KeyMappingAccess {
    @Shadow
    protected InputConstants.Key key;
    @Shadow
    private boolean isDown;
    @Shadow
    private int clickCount;

    @Override
    public InputConstants.Key multikey$getVanillaKey() {
        return this.key;
    }

    @Override
    public void multikey$click() {
        this.clickCount++;
    }

    private KeyMapping multikey$self() {
        return (KeyMapping) (Object) this;
    }

    @Inject(method = "click", at = @At("HEAD"), cancellable = true)
    private static void multikey$click(InputConstants.Key key, CallbackInfo ci) {
        if (BindingManager.isReady()) {
            InputEngine.get().onClick(key);
            ci.cancel();
        }
    }

    @Inject(method = "set", at = @At("HEAD"), cancellable = true)
    private static void multikey$set(InputConstants.Key key, boolean held, CallbackInfo ci) {
        if (BindingManager.isReady()) {
            InputEngine.get().onSet(key, held);
            ci.cancel();
        }
    }

    @Inject(method = "setAll", at = @At("HEAD"), cancellable = true)
    private static void multikey$setAll(CallbackInfo ci) {
        if (BindingManager.isReady()) {
            InputEngine.get().onSetAll();
            ci.cancel();
        }
    }

    @Inject(method = "releaseAll", at = @At("TAIL"))
    private static void multikey$releaseAll(CallbackInfo ci) {
        if (BindingManager.isReady()) {
            InputEngine.get().onReleaseAll();
        }
    }

    @Inject(method = "isDown", at = @At("HEAD"), cancellable = true)
    private void multikey$isDown(CallbackInfoReturnable<Boolean> cir) {
        if (BindingManager.isReady()) {
            cir.setReturnValue(this.isDown && Platform.INSTANCE.isContextActive(this.multikey$self()));
        }
    }

    @Inject(method = "matches", at = @At("HEAD"), cancellable = true)
    private void multikey$matches(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (BindingManager.isReady()) {
            cir.setReturnValue(InputEngine.get().matches(this.multikey$self(), InputConstants.getKey(event)));
        }
    }

    @Inject(method = "matchesMouse", at = @At("HEAD"), cancellable = true)
    private void multikey$matchesMouse(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (BindingManager.isReady()) {
            cir.setReturnValue(InputEngine.get().matches(this.multikey$self(), InputConstants.Type.MOUSE.getOrCreate(event.button())));
        }
    }

    @Inject(method = "getTranslatedKeyMessage", at = @At("HEAD"), cancellable = true)
    private void multikey$getTranslatedKeyMessage(CallbackInfoReturnable<Component> cir) {
        if (BindingManager.isReady()) {
            cir.setReturnValue(BindingNames.primary(this.multikey$self()));
        }
    }

    @Inject(method = "isDefault", at = @At("HEAD"), cancellable = true)
    private void multikey$isDefault(CallbackInfoReturnable<Boolean> cir) {
        if (BindingManager.isReady()) {
            cir.setReturnValue(BindingManager.get().isDefault(this.multikey$self()));
        }
    }

    @Inject(method = "isUnbound", at = @At("HEAD"), cancellable = true)
    private void multikey$isUnbound(CallbackInfoReturnable<Boolean> cir) {
        if (BindingManager.isReady()) {
            cir.setReturnValue(BindingManager.get().getBindings(this.multikey$self()).isEmpty());
        }
    }

    @Inject(method = "same", at = @At("HEAD"), cancellable = true)
    private void multikey$same(KeyMapping other, CallbackInfoReturnable<Boolean> cir) {
        if (BindingManager.isReady()) {
            cir.setReturnValue(Conflicts.collide(this.multikey$self(), other));
        }
    }

    @Inject(method = "setKey", at = @At("TAIL"))
    private void multikey$setKey(InputConstants.Key key, CallbackInfo ci) {
        if (BindingManager.isReady()) {
            BindingManager.get().onExternalRebind(this.multikey$self(), key, 0);
        }
    }
}
