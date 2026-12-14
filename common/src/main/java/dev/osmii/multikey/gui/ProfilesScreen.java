package dev.osmii.multikey.gui;

import static dev.osmii.multikey.core.BindingManager.LOG;

import dev.osmii.multikey.core.BindingManager;
import dev.osmii.multikey.core.ProfileStore;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

public class ProfilesScreen extends Screen {
    private static final AtomicBoolean DIALOG_OPEN = new AtomicBoolean();

    private final Screen parent;
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 33, 84);
    private final BindingManager manager = BindingManager.get();
    private ProfileList list;
    private Button useButton;
    private Button renameButton;
    private Button deleteButton;
    private Button exportButton;

    public ProfilesScreen(Screen parent) {
        super(Component.translatable("multikey.profiles.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.layout.addTitleHeader(this.title, this.font);
        this.list = this.layout.addToContents(new ProfileList());

        LinearLayout footer = this.layout.addToFooter(LinearLayout.vertical().spacing(4));
        footer.defaultCellSetting().alignHorizontallyCenter();
        int w = (Math.min(this.width - 16, 372) - 12) / 4;
        LinearLayout top = footer.addChild(LinearLayout.horizontal().spacing(4));
        LinearLayout middle = footer.addChild(LinearLayout.horizontal().spacing(4));
        footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).width(w * 2 + 4).build());
        this.useButton = top.addChild(button("use", w, () -> this.use(this.selectedName())));
        top.addChild(button("new", w, () -> this.promptName(Component.translatable("multikey.profiles.new.title"), "", name -> this.create(name, null))));
        top.addChild(button("duplicate", w, () -> {
            String source = this.selectedName() != null ? this.selectedName() : this.manager.getActiveProfile();
            this.promptName(Component.translatable("multikey.profiles.duplicate.title", source), source + " copy", name -> this.create(name, source));
        }));
        this.renameButton = top.addChild(button("rename", w, () -> {
            String selected = this.selectedName();
            this.promptName(Component.translatable("multikey.profiles.rename.title", selected), selected,
                name -> this.run("rename", () -> this.manager.renameProfile(selected, name)));
        }));
        this.deleteButton = middle.addChild(button("delete", w, this::deleteSelected));
        middle.addChild(button("import", w, this::importWithDialog));
        this.exportButton = middle.addChild(button("export", w, this::exportSelected));
        middle.addChild(button("folder", w, () -> Util.getPlatform().openPath(this.manager.store.folder("profiles"))));

        this.layout.visitWidgets(this::addRenderableWidget);
        this.refresh();
        this.repositionElements();
    }

    private static Button button(String key, int width, Runnable onPress) {
        return Button.builder(Component.translatable("multikey.profiles." + key), b -> onPress.run()).width(width).build();
    }

    @Override
    protected void repositionElements() {
        this.layout.arrangeElements();
        this.list.updateSize(this.width, this.layout);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        importFiles(this.minecraft, files);
        this.refresh();
    }

    private void refresh() {
        this.list.reload();
        this.updateButtons();
    }

    private void updateButtons() {
        String selected = this.selectedName();
        this.useButton.active = selected != null && !selected.equals(this.manager.getActiveProfile());
        this.renameButton.active = this.deleteButton.active = this.exportButton.active = selected != null;
    }

    private @Nullable String selectedName() {
        ProfileList.Entry entry = this.list.getSelected();
        return entry == null ? null : entry.name;
    }

    private void use(@Nullable String name) {
        if (name != null) {
            this.manager.switchProfile(name);
            this.refresh();
        }
    }

    private void deleteSelected() {
        String selected = this.selectedName();
        this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                this.run("delete", () -> this.manager.deleteProfile(selected));
            }
            this.minecraft.setScreen(this);
        }, Component.translatable("multikey.profiles.delete.title"), Component.translatable("multikey.profiles.delete.message", selected)));
    }

    private void importWithDialog() {
        String title = Component.translatable("multikey.profiles.import").getString();
        String folder = this.manager.store.folder("exports").toAbsolutePath() + File.separator;
        fileDialog(stack -> TinyFileDialogs.tinyfd_openFileDialog(title, folder, stack.pointers(stack.UTF8("*.json"), stack.UTF8("*.txt")),
            "MultiKey profile or options.txt", false), path -> {
                importFiles(this.minecraft, List.of(path));
                if (this.minecraft.screen == this) {
                    this.refresh();
                }
            });
    }

    private void exportSelected() {
        String selected = this.selectedName();
        String title = Component.translatable("multikey.profiles.export").getString();
        String suggested = this.manager.store.folder("exports").resolve(selected + ".json").toAbsolutePath().toString();
        fileDialog(stack -> TinyFileDialogs.tinyfd_saveFileDialog(title, suggested, stack.pointers(stack.UTF8("*.json")), "MultiKey profile"), path -> {
            Path target = path.getFileName().toString().contains(".") ? path : path.resolveSibling(path.getFileName() + ".json");
            if (this.run("export", () -> this.manager.exportProfile(selected, target))) {
                toast(this.minecraft, Component.translatable("multikey.profiles.exported", selected), Component.literal(target.toString()));
            }
        });
    }

    private void create(String name, @Nullable String copyFrom) {
        this.run("create", () -> this.manager.createProfile(name, copyFrom));
    }

    private interface IoAction {
        void run() throws IOException;
    }

    private boolean run(String operation, IoAction action) {
        try {
            action.run();
            return true;
        } catch (IOException e) {
            LOG.error("Profile operation failed", e);
            toast(this.minecraft, Component.translatable("multikey.profiles." + operation + ".failed"), Component.literal(String.valueOf(e.getMessage())));
            return false;
        }
    }

    private void promptName(Component title, String initial, Consumer<String> action) {
        this.minecraft.setScreen(new TextPrompt(title, initial, name -> {
            if (name != null && !name.isBlank()) {
                action.accept(name);
            }
            this.minecraft.setScreen(this);
        }));
    }

    private static void fileDialog(Function<MemoryStack, @Nullable String> dialog, Consumer<Path> callback) {
        if (!DIALOG_OPEN.compareAndSet(false, true)) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        Thread.ofPlatform().daemon().name("MultiKey file dialog").start(() -> {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                String path = dialog.apply(stack);
                if (path != null && !path.isBlank()) {
                    Path result = Path.of(path);
                    minecraft.execute(() -> callback.accept(result));
                }
            } catch (Throwable t) {
                LOG.warn("Native file dialog failed", t);
            } finally {
                DIALOG_OPEN.set(false);
            }
        });
    }

    static void importFiles(Minecraft minecraft, List<Path> files) {
        for (Path file : files) {
            try {
                String name = BindingManager.get().importProfile(file);
                toast(minecraft, Component.translatable("multikey.profiles.imported", name), Component.literal(file.getFileName().toString()));
            } catch (IOException | RuntimeException e) {
                LOG.error("Failed to import {}", file, e);
                toast(minecraft, Component.translatable("multikey.profiles.import.failed", file.getFileName().toString()),
                    Component.literal(String.valueOf(e.getMessage())));
            }
        }
    }

    private static void toast(Minecraft minecraft, Component title, Component message) {
        SystemToast.addOrUpdate(minecraft.getToastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, title, message);
    }

    final class ProfileList extends ObjectSelectionList<ProfileList.Entry> {
        ProfileList() {
            super(ProfilesScreen.this.minecraft, ProfilesScreen.this.width, ProfilesScreen.this.layout.getContentHeight(),
                ProfilesScreen.this.layout.getHeaderHeight(), 20);
        }

        void reload() {
            String previous = ProfilesScreen.this.selectedName();
            String active = ProfilesScreen.this.manager.getActiveProfile();
            this.clearEntries();
            Entry toSelect = null;
            for (String name : ProfilesScreen.this.manager.getProfiles()) {
                Entry entry = new Entry(name, name.equals(active));
                this.addEntry(entry);
                if (name.equals(previous) || previous == null && entry.active) {
                    toSelect = entry;
                }
            }
            this.setSelected(toSelect);
        }

        @Override
        public void setSelected(@Nullable Entry entry) {
            super.setSelected(entry);
            if (ProfilesScreen.this.useButton != null) {
                ProfilesScreen.this.updateButtons();
            }
        }

        @Override
        public int getRowWidth() {
            return 260;
        }

        final class Entry extends ObjectSelectionList.Entry<Entry> {
            final String name;
            final boolean active;

            Entry(String name, boolean active) {
                this.name = name;
                this.active = active;
            }

            @Override
            public Component getNarration() {
                return Component.literal(this.name);
            }

            @Override
            public void renderContent(GuiGraphics graphics, int mouseX, int mouseY, boolean hovering, float partialTick) {
                Component label = this.active
                    ? Component.literal(this.name).withStyle(ChatFormatting.GREEN).append(Component.translatable("multikey.profiles.active").withStyle(ChatFormatting.GRAY))
                    : Component.literal(this.name);
                graphics.drawCenteredString(ProfilesScreen.this.font, label, this.getContentXMiddle(), this.getContentYMiddle() - ProfilesScreen.this.font.lineHeight / 2, 0xFFFFFFFF);
            }

            @Override
            public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
                ProfileList.this.setSelected(this);
                if (isDoubleClick) {
                    ProfilesScreen.this.use(this.name);
                }
                return true;
            }

            @Override
            public boolean keyPressed(KeyEvent event) {
                if (event.isSelection()) {
                    ProfileList.this.setSelected(this);
                    ProfilesScreen.this.use(this.name);
                    return true;
                }
                return false;
            }
        }
    }

    private static final class TextPrompt extends Screen {
        private final String initial;
        private final Consumer<@Nullable String> callback;
        private final LinearLayout layout = LinearLayout.vertical().spacing(8);
        private EditBox input;

        TextPrompt(Component title, String initial, Consumer<@Nullable String> callback) {
            super(title);
            this.initial = initial;
            this.callback = callback;
        }

        @Override
        protected void init() {
            this.layout.defaultCellSetting().alignHorizontallyCenter();
            this.layout.addChild(new StringWidget(this.title, this.font));
            this.input = this.layout.addChild(new EditBox(this.font, 220, 20, this.title));
            this.input.setMaxLength(ProfileStore.MAX_NAME_LENGTH);
            this.input.setValue(this.initial);
            LinearLayout buttons = this.layout.addChild(LinearLayout.horizontal().spacing(8));
            buttons.addChild(Button.builder(CommonComponents.GUI_DONE, b -> this.callback.accept(this.input.getValue())).width(106).build());
            buttons.addChild(Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose()).width(106).build());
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
}
