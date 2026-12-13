package dev.osmii.multikey.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.api.KeySequence;
import dev.osmii.multikey.api.KeyStroke;
import dev.osmii.multikey.api.Modifier;
import dev.osmii.multikey.api.MultiKeyApi;
import dev.osmii.multikey.core.BindingManager;
import dev.osmii.multikey.core.BindingNames;
import dev.osmii.multikey.core.DebugCombos;
import dev.osmii.multikey.core.InputEngine;
import java.nio.file.Path;
import java.util.ArrayList;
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

/**
 * Replacement for the vanilla Key Binds screen: multiple bindings per control, modifier and chord recording, search,
 * filters, collapsible categories and profiles.
 */
public class MultiKeyScreen extends OptionsSubScreen {
    static final int CONTENT_WIDTH = 440;
    /** The binding index that stands for "add a new binding" rather than an existing one. */
    static final int NEW_BINDING = -1;
    private static final Component TITLE = Component.translatable("controls.keybinds.title");
    private static final int HEADER_HEIGHT = 82;

    private static BindingFilter lastFilter = BindingFilter.ALL;
    private static String lastSearch = "";

    private BindingList bindingList;
    private EditBox searchBox;
    private Button collapseButton;
    private Button profileButton;
    private Button resetAllButton;
    private BindingFilter filter = lastFilter;
    private @Nullable Recording recording;
    private final BindingManager manager = BindingManager.get();
    private final MultiKeyApi.ChangeListener changeListener = mapping -> this.rebuildList();

    public MultiKeyScreen(Screen lastScreen, Options options) {
        super(lastScreen, options, TITLE);
    }

    @Override
    protected void init() {
        super.init();
        this.rebuildList();
    }

    @Override
    protected void addTitle() {
        this.layout.setHeaderHeight(HEADER_HEIGHT);
        LinearLayout header = this.layout.addToHeader(LinearLayout.vertical().spacing(4));
        header.defaultCellSetting().alignHorizontallyCenter();
        header.addChild(new StringWidget(this.title, this.font), settings -> settings.paddingBottom(2));

        int toolbarWidth = Math.min(this.width - 16, CONTENT_WIDTH);
        int halfWidth = (toolbarWidth - 4) / 2;
        this.searchBox = new EditBox(this.font, toolbarWidth, 20, Component.translatable("multikey.search"));
        this.searchBox.setHint(Component.translatable("multikey.search.hint").withStyle(EditBox.SEARCH_HINT_STYLE));
        this.searchBox.setValue(lastSearch);
        this.searchBox.setResponder(text -> {
            lastSearch = text;
            this.rebuildList();
        });
        header.addChild(this.searchBox);
        LinearLayout toolbar = header.addChild(LinearLayout.horizontal().spacing(4));
        toolbar.addChild(CycleButton.builder(BindingFilter::label, this.filter)
            .withValues(BindingFilter.values())
            .create(0, 0, halfWidth, 20, Component.translatable("multikey.filter"), (button, value) -> {
                this.filter = value;
                lastFilter = value;
                this.rebuildList();
            }));
        this.collapseButton = toolbar.addChild(Button.builder(Component.empty(), b -> this.bindingList.toggleCollapseAll())
            .width(halfWidth)
            .build());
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
        this.profileButton = footer.addChild(Button.builder(Component.empty(),
                b -> this.minecraft.setScreen(new ProfilesScreen(this)))
            .width(profileWidth)
            .build());
        this.resetAllButton = footer.addChild(Button.builder(Component.translatable("controls.resetAll"), b -> this.confirmResetAll())
            .width(otherWidth)
            .build());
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

    String searchText() {
        return this.searchBox.getValue();
    }

    BindingFilter filter() {
        return this.filter;
    }

    void rebuildList() {
        if (this.bindingList == null) {
            return;
        }
        this.bindingList.rebuild();
        this.profileButton.setMessage(Component.translatable("multikey.profile.button", this.manager.getActiveProfile()));
        this.collapseButton.setMessage(Component.translatable(this.bindingList.anyCategoryExpanded() ? "multikey.collapse_all" : "multikey.expand_all"));
        this.resetAllButton.active = false;
        for (KeyMapping mapping : this.options.keyMappings) {
            if (!this.manager.isDefault(mapping)) {
                this.resetAllButton.active = true;
                break;
            }
        }
    }

    private void confirmResetAll() {
        this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                this.manager.resetAll();
            }
            this.minecraft.setScreen(this);
        }, Component.translatable("multikey.reset_all.title"),
            Component.translatable("multikey.reset_all.message", this.manager.getActiveProfile())));
    }

    void removeBinding(KeyMapping mapping, int index) {
        List<KeySequence> bindings = new ArrayList<>(this.manager.getBindings(mapping));
        if (index >= 0 && index < bindings.size()) {
            bindings.remove(index);
            this.manager.setBindings(mapping, bindings);
        }
    }

    private static final class Recording {
        final KeyMapping mapping;
        final int index;
        final List<KeyStroke> strokes = new ArrayList<>();
        final Set<InputConstants.Key> down = new HashSet<>();
        /** A modifier key that was pressed with nothing else since; released alone it becomes a stroke. */
        InputConstants.@Nullable Key loneModifier;

        Recording(KeyMapping mapping, int index) {
            this.mapping = mapping;
            this.index = index;
        }
    }

    private void setRecording(@Nullable Recording recording) {
        this.recording = recording;
        InputEngine.get().setRecording(recording != null);
    }

    boolean isRecording(KeyMapping mapping, int index) {
        return this.recording != null && this.recording.mapping == mapping && this.recording.index == index;
    }

    void startRecording(KeyMapping mapping, int index) {
        this.setRecording(new Recording(mapping, index));
        this.rebuildList();
    }

    Component recordingPreview() {
        Recording rec = this.recording;
        if (rec == null) {
            return Component.empty();
        }
        MutableComponent preview = BindingNames.prefix(rec.mapping);
        if (!rec.strokes.isEmpty()) {
            preview.append(KeySequence.displayName(rec.strokes)).append(" → ");
        }
        int held = InputEngine.heldModifierMask();
        for (Modifier modifier : Modifier.values()) {
            if ((held & modifier.glfwMask()) != 0) {
                preview.append(modifier.label()).append("+");
            }
        }
        return preview.append("…");
    }

    private void addStroke(KeyStroke stroke) {
        Recording rec = this.recording;
        if (rec == null) {
            return;
        }
        rec.strokes.add(stroke);
        if (rec.strokes.size() >= KeySequence.MAX_LENGTH) {
            this.finishRecording();
        } else {
            this.bindingList.refreshLabels();
        }
    }

    private void finishRecording() {
        Recording rec = this.recording;
        if (rec == null) {
            return;
        }
        this.setRecording(null);
        List<KeySequence> bindings = new ArrayList<>(this.manager.getBindings(rec.mapping));
        boolean replacing = rec.index != NEW_BINDING && rec.index < bindings.size();
        if (rec.strokes.isEmpty()) {
            // Like vanilla: Esc right away unbinds.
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
            return true;
        }
        if (!rec.down.add(key) || DebugCombos.isImpliedKey(rec.mapping, key)) {
            return true;
        }
        if (Modifier.ofKey(key) != null) {
            rec.loneModifier = key;
            this.bindingList.refreshLabels();
            return true;
        }
        rec.loneModifier = null;
        this.addStroke(KeyStroke.ofMask(key, event.modifiers() | InputEngine.heldModifierMask()));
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
            rec.loneModifier = null;
            this.addStroke(KeyStroke.ofMask(key, InputEngine.heldModifierMask()));
        } else {
            this.bindingList.refreshLabels();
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
        if (!DebugCombos.isImpliedKey(rec.mapping, button)) {
            rec.loneModifier = null;
            this.addStroke(KeyStroke.ofMask(button, event.modifiers() | InputEngine.heldModifierMask()));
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
