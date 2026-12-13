package dev.osmii.multikey.gui;

import dev.osmii.multikey.api.KeySequence;
import dev.osmii.multikey.api.KeyStroke;
import dev.osmii.multikey.core.Binding;
import dev.osmii.multikey.core.BindingManager;
import dev.osmii.multikey.core.InputEngine;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Small overlay listing what can follow while a chord is in progress, like an editor's status bar. */
public final class ChordHint {
    private static final int MAX_LINES = 6;

    private ChordHint() {
    }

    public static void render(GuiGraphics graphics) {
        if (!BindingManager.isReady() || !BindingManager.get().settings().showChordHint) {
            return;
        }
        InputEngine engine = InputEngine.get();
        List<Binding> continuations = engine.pendingContinuations();
        if (continuations.isEmpty()) {
            return;
        }
        List<KeyStroke> pending = engine.pendingChord();
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        int x = 8;
        int lines = Math.min(continuations.size(), MAX_LINES) + 1 + (continuations.size() > MAX_LINES ? 1 : 0);
        int y = graphics.guiHeight() - 48 - lines * (font.lineHeight + 2);
        Component header = KeySequence.displayName(pending).append("…").withStyle(ChatFormatting.YELLOW);
        int width = font.width(header);
        for (int i = 0; i < Math.min(continuations.size(), MAX_LINES); i++) {
            width = Math.max(width, font.width(line(continuations.get(i), pending.size())));
        }
        graphics.fill(x - 4, y - 4, x + width + 4, y + lines * (font.lineHeight + 2) + 2, 0xB0000000);
        graphics.drawString(font, header, x, y, 0xFFFFFFFF);
        y += font.lineHeight + 2;
        for (int i = 0; i < Math.min(continuations.size(), MAX_LINES); i++) {
            graphics.drawString(font, line(continuations.get(i), pending.size()), x, y, 0xFFFFFFFF);
            y += font.lineHeight + 2;
        }
        if (continuations.size() > MAX_LINES) {
            graphics.drawString(font, Component.translatable("multikey.chord.more", continuations.size() - MAX_LINES)
                .withStyle(ChatFormatting.GRAY), x, y, 0xFFFFFFFF);
        }
    }

    private static Component line(Binding chord, int done) {
        List<KeyStroke> rest = chord.sequence().strokes().subList(done, chord.sequence().length());
        return Component.empty()
            .append(KeySequence.displayName(rest).withStyle(ChatFormatting.AQUA))
            .append(Component.literal("  "))
            .append(Component.translatable(chord.mapping().getName()).withStyle(ChatFormatting.GRAY));
    }
}
