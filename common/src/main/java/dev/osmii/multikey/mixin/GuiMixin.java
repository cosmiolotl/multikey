package dev.osmii.multikey.mixin;

import dev.osmii.multikey.api.KeySequence;
import dev.osmii.multikey.api.KeyStroke;
import dev.osmii.multikey.core.BindingManager;
import dev.osmii.multikey.core.InputEngine;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void multikey$renderChordHint(GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (!BindingManager.isReady() || !BindingManager.get().settings.showChordHint) {
            return;
        }
        List<InputEngine.Binding> continuations = InputEngine.pendingContinuations();
        if (continuations.isEmpty()) {
            return;
        }
        List<KeyStroke> pending = InputEngine.pendingChord();
        List<Component> lines = new ArrayList<>();
        lines.add(KeySequence.displayName(pending).append("…").withStyle(ChatFormatting.YELLOW));
        for (InputEngine.Binding chord : continuations.subList(0, Math.min(continuations.size(), 6))) {
            lines.add(KeySequence.displayName(chord.sequence().strokes().subList(pending.size(), chord.sequence().length()))
                .withStyle(ChatFormatting.AQUA)
                .append("  ")
                .append(Component.translatable(chord.mapping().getName()).withStyle(ChatFormatting.GRAY)));
        }
        if (continuations.size() > 6) {
            lines.add(Component.translatable("multikey.chord.more", continuations.size() - 6).withStyle(ChatFormatting.GRAY));
        }
        Font font = Minecraft.getInstance().font;
        int lineHeight = font.lineHeight + 2;
        int y = graphics.guiHeight() - 48 - lines.size() * lineHeight;
        int width = lines.stream().mapToInt(font::width).max().orElse(0);
        graphics.fill(4, y - 4, 12 + width, y + lines.size() * lineHeight + 2, 0xB0000000);
        for (Component line : lines) {
            graphics.drawString(font, line, 8, y, 0xFFFFFFFF);
            y += lineHeight;
        }
    }
}
