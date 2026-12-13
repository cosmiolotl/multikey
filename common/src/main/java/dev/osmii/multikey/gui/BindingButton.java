package dev.osmii.multikey.gui;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;

/** A button that also reacts to right clicks (used to remove a binding). */
final class BindingButton extends Button.Plain {
    private final Runnable onRightClick;

    BindingButton(int width, Component message, OnPress onPress, Runnable onRightClick, CreateNarration narration) {
        super(0, 0, width, 20, message, onPress, narration);
        this.onRightClick = onRightClick;
    }

    @Override
    protected boolean isValidClickButton(MouseButtonInfo buttonInfo) {
        return buttonInfo.button() == 0 || buttonInfo.button() == 1;
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean isDoubleClick) {
        if (event.button() == 1) {
            this.onRightClick.run();
        } else {
            super.onClick(event, isDoubleClick);
        }
    }
}
