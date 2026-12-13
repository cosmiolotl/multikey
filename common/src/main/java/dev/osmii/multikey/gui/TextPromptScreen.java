package dev.osmii.multikey.gui;

import java.util.function.Consumer;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Asks for a single line of text, e.g. a profile name. The callback receives {@code null} when cancelled. */
final class TextPromptScreen extends Screen {
    private final String initial;
    private final int maxLength;
    private final Consumer<@Nullable String> callback;
    private final LinearLayout layout = LinearLayout.vertical().spacing(8);
    private EditBox input;

    TextPromptScreen(Component title, String initial, int maxLength, Consumer<@Nullable String> callback) {
        super(title);
        this.initial = initial;
        this.maxLength = maxLength;
        this.callback = callback;
    }

    @Override
    protected void init() {
        this.layout.defaultCellSetting().alignHorizontallyCenter();
        this.layout.addChild(new StringWidget(this.title, this.font));
        this.input = this.layout.addChild(new EditBox(this.font, 220, 20, this.title));
        this.input.setMaxLength(this.maxLength);
        this.input.setValue(this.initial);
        LinearLayout buttons = this.layout.addChild(LinearLayout.horizontal().spacing(8));
        buttons.addChild(Button.builder(CommonComponents.GUI_DONE, b -> this.callback.accept(this.input.getValue())).width(106).build());
        buttons.addChild(Button.builder(CommonComponents.GUI_CANCEL, b -> this.callback.accept(null)).width(106).build());
        this.layout.visitWidgets(this::addRenderableWidget);
        this.repositionElements();
    }

    @Override
    protected void repositionElements() {
        this.layout.arrangeElements();
        FrameLayout.centerInRectangle(this.layout, this.getRectangle());
    }

    @Override
    protected void setInitialFocus() {
        this.setInitialFocus(this.input);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation()) {
            this.callback.accept(this.input.getValue());
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        this.callback.accept(null);
    }
}
