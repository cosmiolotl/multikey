package dev.osmii.multikey.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.api.KeySequence;
import dev.osmii.multikey.api.KeyStroke;
import dev.osmii.multikey.api.Modifier;
import dev.osmii.multikey.api.MultiKeyApi;
import dev.osmii.multikey.core.BindingManager;
import dev.osmii.multikey.core.InputEngine;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

public class MultiKeyScreen extends OptionsSubScreen {
    static final int CONTENT_WIDTH = 440;
    static final int NEW_BINDING = -1;

    private static BindingList.Filter lastFilter = BindingList.Filter.ALL;
    private static String lastSearch = "";

    BindingList.Filter filter = lastFilter;
    EditBox searchBox;
    private BindingList bindingList;
    private Button collapseButton;
    private Button profileButton;
    private Button resetAllButton;
    private @Nullable Recording recording;
    private final BindingManager manager = BindingManager.get();
    private final MultiKeyApi.ChangeListener changeListener = mapping -> this.rebuildList();

    private static final class Recording {
        final KeyMapping mapping;
        final int index;
        final List<KeyStroke> strokes = new ArrayList<>();
        final Set<InputConstants.Key> down = new HashSet<>();
        InputConstants.@Nullable Key loneModifier;

        Recording(KeyMapping mapping, int index) {
            this.mapping = mapping;
            this.index = index;
        }
    }

    public MultiKeyScreen(Screen lastScreen, Options options) {
        super(lastScreen, options, Component.translatable("controls.keybinds.title"));
    }

    @Override
    protected void init() {
        super.init();
        this.rebuildList();
    }

    @Override
    protected void addTitle() {
        this.layout.setHeaderHeight(82);
        LinearLayout header = this.layout.addToHeader(LinearLayout.vertical().spacing(4));
        header.defaultCellSetting().alignHorizontallyCenter();
        header.addChild(new StringWidget(this.title, this.font), settings -> settings.paddingBottom(2));

        int toolbarWidth = Math.min(this.width - 16, CONTENT_WIDTH);
        int halfWidth = (toolbarWidth - 4) / 2;
        this.searchBox = header.addChild(new EditBox(this.font, toolbarWidth, 20, Component.translatable("multikey.search")));
        this.searchBox.setHint(Component.translatable("multikey.search.hint").withStyle(EditBox.SEARCH_HINT_STYLE));
        this.searchBox.setValue(lastSearch);
        this.searchBox.setResponder(text -> {
            lastSearch = text;
            this.rebuildList();
        });
        LinearLayout toolbar = header.addChild(LinearLayout.horizontal().spacing(4));
        toolbar.addChild(CycleButton.builder(BindingList.Filter::label, this.filter)
            .withValues(BindingList.Filter.values())
            .create(0, 0, halfWidth, 20, Component.translatable("multikey.filter"), (button, value) -> {
                this.filter = lastFilter = value;
                this.rebuildList();
            }));
        this.collapseButton = toolbar.addChild(Button.builder(Component.empty(), b -> this.bindingList.toggleCollapseAll()).width(halfWidth).build());
    }

    @Override
    protected void addContents() {
        this.bindingList = this.layout.addToContents(new BindingList(this, this.minecraft));
    }

    @Override
    protected void addOptions() {
    }

    @Override
    protected void addFooter() {
        LinearLayout footer = this.layout.addToFooter(LinearLayout.horizontal().spacing(8));
        int footerWidth = Math.min(this.width - 16, CONTENT_WIDTH);
        int profileWidth = footerWidth * 2 / 5;
        int otherWidth = (footerWidth - profileWidth - 16) / 2;
        this.profileButton = footer.addChild(Button.builder(Component.empty(), b -> this.minecraft.setScreen(new ProfilesScreen(this))).width(profileWidth).build());
        this.resetAllButton = footer.addChild(Button.builder(Component.translatable("controls.resetAll"), b -> this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                this.manager.resetAll();
            }
            this.minecraft.setScreen(this);
        }, Component.translatable("multikey.reset_all.title"), Component.translatable("multikey.reset_all.message", this.manager.getActiveProfile())))).width(otherWidth).build());
        footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).width(otherWidth).build());
    }

    @Override
    protected void repositionElements() {
        this.layout.arrangeElements();
        this.bindingList.updateSize(this.width, this.layout);
    }

    @Override
    protected void setInitialFocus() {
        this.setInitialFocus(this.searchBox);
    }

    @Override
    public void added() {
        super.added();
        this.manager.addChangeListener(this.changeListener);
    }

    @Override
    public void removed() {
        this.manager.removeChangeListener(this.changeListener);
        this.setRecording(null);
        super.removed();
    }

    void rebuildList() {
        if (this.bindingList == null) {
            return;
        }
        this.bindingList.rebuild();
        this.profileButton.setMessage(Component.translatable("multikey.profile.button", this.manager.getActiveProfile()));
        this.collapseButton.setMessage(Component.translatable(this.bindingList.anyCategoryExpanded() ? "multikey.collapse_all" : "multikey.expand_all"));
        this.resetAllButton.active = Arrays.stream(this.options.keyMappings).anyMatch(mapping -> !this.manager.isDefault(mapping));
    }

    void removeBinding(KeyMapping mapping, int index) {
        List<KeySequence> bindings = new ArrayList<>(this.manager.getBindings(mapping));
        if (index >= 0 && index < bindings.size()) {
            bindings.remove(index);
            this.manager.setBindings(mapping, bindings);
        }
    }

    private void setRecording(@Nullable Recording recording) {
        this.recording = recording;
        InputEngine.recording = recording != null;
    }

    boolean isRecording(KeyMapping mapping, int index) {
        return this.recording != null && this.recording.mapping == mapping && this.recording.index == index;
    }

    void startRecording(KeyMapping mapping, int index) {
        this.setRecording(new Recording(mapping, index));
        this.rebuildList();
    }

    MutableComponent recordingPreview() {
        if (this.recording == null) {
            return Component.empty();
        }
        MutableComponent preview = BindingManager.prefix(this.recording.mapping);
        if (!this.recording.strokes.isEmpty()) {
            preview.append(KeySequence.displayName(this.recording.strokes)).append(" → ");
        }
        Modifier.fromMask(InputEngine.heldModifierMask()).forEach(modifier -> preview.append(modifier.label()).append("+"));
        return preview.append("…");
    }

    private void addStroke(KeyStroke stroke) {
        this.recording.loneModifier = null;
        this.recording.strokes.add(stroke);
        if (this.recording.strokes.size() >= KeySequence.MAX_LENGTH) {
            this.finishRecording();
        }
    }

    private void finishRecording() {
        Recording rec = this.recording;
        this.setRecording(null);
        List<KeySequence> bindings = new ArrayList<>(this.manager.getBindings(rec.mapping));
        boolean replacing = rec.index != NEW_BINDING && rec.index < bindings.size();
        if (rec.strokes.isEmpty()) {
            if (replacing) {
                bindings.remove(rec.index);
            }
        } else {
            KeySequence sequence = KeySequence.of(rec.strokes);
            int existing = bindings.indexOf(sequence);
            if (replacing) {
                bindings.set(rec.index, sequence);
                if (existing >= 0 && existing != rec.index) {
                    bindings.remove(existing);
                }
            } else if (existing < 0) {
                bindings.add(sequence);
            }
        }
        if (bindings.equals(this.manager.getBindings(rec.mapping))) {
            this.rebuildList();
        } else {
            this.manager.setBindings(rec.mapping, bindings);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        Recording rec = this.recording;
        if (rec == null) {
            return super.keyPressed(event);
        }
        InputConstants.Key key = InputConstants.getKey(event);
        if (event.isEscape()) {
            this.finishRecording();
        } else if (rec.down.add(key) && !BindingManager.isImpliedKey(rec.mapping, key)) {
            if (Modifier.ofKey(key) != null) {
                rec.loneModifier = key;
            } else {
                this.addStroke(new KeyStroke(key, event.modifiers() | InputEngine.heldModifierMask()));
            }
        }
        return true;
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        Recording rec = this.recording;
        if (rec == null) {
            return super.keyReleased(event);
        }
        InputConstants.Key key = InputConstants.getKey(event);
        rec.down.remove(key);
        if (key.equals(rec.loneModifier)) {
            this.addStroke(new KeyStroke(key, InputEngine.heldModifierMask()));
        }
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        Recording rec = this.recording;
        if (rec == null) {
            return super.mouseClicked(event, isDoubleClick);
        }
        InputConstants.Key button = InputConstants.Type.MOUSE.getOrCreate(event.button());
        if (!BindingManager.isImpliedKey(rec.mapping, button)) {
            this.addStroke(new KeyStroke(button, event.modifiers() | InputEngine.heldModifierMask()));
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return this.recording != null || super.mouseReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return this.recording != null || super.charTyped(event);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return this.recording == null;
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        ProfilesScreen.importFiles(this.minecraft, files);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (this.recording != null) {
            this.bindingList.refreshLabels();
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        if (this.recording != null) {
            Component hint = Component.translatable("multikey.recording.hint").withStyle(ChatFormatting.YELLOW);
            int width = this.font.width(hint);
            int y = this.height - this.layout.getFooterHeight() - 6 - this.font.lineHeight;
            graphics.fill(this.width / 2 - width / 2 - 4, y - 3, this.width / 2 + width / 2 + 4, y + this.font.lineHeight + 2, 0xE0000000);
            graphics.drawCenteredString(this.font, hint, this.width / 2, y, 0xFFFFFFFF);
        }
    }
}
