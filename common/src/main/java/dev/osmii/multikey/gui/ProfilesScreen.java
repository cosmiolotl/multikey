package dev.osmii.multikey.gui;

import dev.osmii.multikey.MultiKey;
import dev.osmii.multikey.core.BindingManager;
import dev.osmii.multikey.core.ProfileStore;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.toasts.SystemToast;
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

public class ProfilesScreen extends Screen {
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
        this.list = this.layout.addToContents(new ProfileList(this.minecraft));

        LinearLayout footer = this.layout.addToFooter(LinearLayout.vertical().spacing(4));
        footer.defaultCellSetting().alignHorizontallyCenter();
        int rowWidth = Math.min(this.width - 16, 372);
        int w = (rowWidth - 12) / 4;
        LinearLayout top = footer.addChild(LinearLayout.horizontal().spacing(4));
        this.useButton = top.addChild(Button.builder(Component.translatable("multikey.profiles.use"), b -> this.useSelected()).width(w).build());
        top.addChild(Button.builder(Component.translatable("multikey.profiles.new"), b -> this.promptName(
                Component.translatable("multikey.profiles.new.title"), "", name -> this.create(name, null)))
            .width(w).build());
        top.addChild(Button.builder(Component.translatable("multikey.profiles.duplicate"), b -> this.duplicateSelected())
            .width(w).build());
        this.renameButton = top.addChild(Button.builder(Component.translatable("multikey.profiles.rename"), b -> this.renameSelected()).width(w).build());

        LinearLayout middle = footer.addChild(LinearLayout.horizontal().spacing(4));
        this.deleteButton = middle.addChild(Button.builder(Component.translatable("multikey.profiles.delete"), b -> this.deleteSelected()).width(w).build());
        middle.addChild(Button.builder(Component.translatable("multikey.profiles.import"), b -> this.importWithDialog())
            .width(w).build());
        this.exportButton = middle.addChild(Button.builder(Component.translatable("multikey.profiles.export"), b -> this.exportSelected())
            .width(w).build());
        middle.addChild(Button.builder(Component.translatable("multikey.profiles.folder"), b -> this.openFolder())
            .width(w).build());

        footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).width(w * 2 + 4).build());

        this.layout.visitWidgets(this::addRenderableWidget);
        this.refresh();
        this.repositionElements();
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
        boolean hasSelection = selected != null;
        this.useButton.active = hasSelection && !selected.equals(this.manager.getActiveProfile());
        this.renameButton.active = hasSelection;
        this.deleteButton.active = hasSelection;
        this.exportButton.active = hasSelection;
    }

    private @Nullable String selectedName() {
        ProfileList.Entry entry = this.list.getSelected();
        return entry == null ? null : entry.name;
    }

    private void useSelected() {
        String name = this.selectedName();
        if (name != null) {
            this.manager.switchProfile(name);
            this.refresh();
        }
    }

    private void duplicateSelected() {
        String selected = this.selectedName();
        String source = selected != null ? selected : this.manager.getActiveProfile();
        this.promptName(Component.translatable("multikey.profiles.duplicate.title", source), source + " copy",
            name -> this.create(name, source));
    }

    private void create(String name, @Nullable String copyFrom) {
        try {
            this.manager.createProfile(name, copyFrom);
        } catch (IOException e) {
            this.error("multikey.profiles.create.failed", e);
        }
    }

    private void renameSelected() {
        String name = this.selectedName();
        if (name == null) {
            return;
        }
        this.promptName(Component.translatable("multikey.profiles.rename.title", name), name, newName -> {
            try {
                this.manager.renameProfile(name, newName);
            } catch (IOException e) {
                this.error("multikey.profiles.rename.failed", e);
            }
        });
    }

    private void deleteSelected() {
        String name = this.selectedName();
        if (name == null) {
            return;
        }
        this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                try {
                    this.manager.deleteProfile(name);
                } catch (IOException e) {
                    this.error("multikey.profiles.delete.failed", e);
                }
            }
            this.minecraft.setScreen(this);
        }, Component.translatable("multikey.profiles.delete.title"), Component.translatable("multikey.profiles.delete.message", name)));
    }

    private void promptName(Component title, String initial, Consumer<String> action) {
        this.minecraft.setScreen(new TextPromptScreen(title, initial, ProfileStore.MAX_NAME_LENGTH, name -> {
            if (name != null && !name.isBlank()) {
                action.accept(name);
            }
            this.minecraft.setScreen(this);
        }));
    }

    private void importWithDialog() {
        FileDialogs.open(Component.translatable("multikey.profiles.import").getString(), this.manager.store().exportsFolder(), path -> {
            if (path != null) {
                importFiles(this.minecraft, List.of(path));
                if (this.minecraft.screen == this) {
                    this.refresh();
                }
            }
        });
    }

    private void exportSelected() {
        String name = this.selectedName();
        if (name == null) {
            return;
        }
        Path suggested = this.manager.store().exportsFolder().resolve(name + ".json");
        FileDialogs.save(Component.translatable("multikey.profiles.export").getString(), suggested, path -> {
            Path target = path;
            if (target == null) {
                return;
            }
            if (!target.getFileName().toString().contains(".")) {
                target = target.resolveSibling(target.getFileName() + ".json");
            }
            try {
                this.manager.exportProfile(name, target);
                toast(this.minecraft, Component.translatable("multikey.profiles.exported", name), Component.literal(target.toString()));
            } catch (IOException e) {
                this.error("multikey.profiles.export.failed", e);
            }
        });
    }

    private void openFolder() {
        Util.getPlatform().openPath(this.manager.store().profilesFolder());
    }

    private void error(String key, Exception e) {
        MultiKey.LOG.error("Profile operation failed", e);
        toast(this.minecraft, Component.translatable(key), Component.literal(String.valueOf(e.getMessage())));
    }

    static void importFiles(Minecraft minecraft, List<Path> files) {
        for (Path file : files) {
            try {
                String name = BindingManager.get().importProfile(file);
                toast(minecraft, Component.translatable("multikey.profiles.imported", name), Component.literal(file.getFileName().toString()));
            } catch (IOException | RuntimeException e) {
                MultiKey.LOG.error("Failed to import {}", file, e);
                toast(minecraft, Component.translatable("multikey.profiles.import.failed", file.getFileName().toString()),
                    Component.literal(String.valueOf(e.getMessage())));
            }
        }
    }

    private static void toast(Minecraft minecraft, Component title, Component message) {
        SystemToast.addOrUpdate(minecraft.getToastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, title, message);
    }

    final class ProfileList extends ObjectSelectionList<ProfileList.Entry> {
        ProfileList(Minecraft minecraft) {
            super(minecraft, ProfilesScreen.this.width, ProfilesScreen.this.layout.getContentHeight(),
                ProfilesScreen.this.layout.getHeaderHeight(), 20);
        }

        void reload() {
            String previous = ProfilesScreen.this.selectedName();
            this.clearEntries();
            String active = ProfilesScreen.this.manager.getActiveProfile();
            Entry toSelect = null;
            for (String name : ProfilesScreen.this.manager.getProfiles()) {
                Entry entry = new Entry(name, name.equals(active));
                this.addEntry(entry);
                if (name.equals(previous) || (previous == null && entry.active)) {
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
                var font = ProfilesScreen.this.font;
                Component label = this.active
                    ? Component.literal(this.name).withStyle(ChatFormatting.GREEN).append(Component.translatable("multikey.profiles.active").withStyle(ChatFormatting.GRAY))
                    : Component.literal(this.name);
                graphics.drawCenteredString(font, label, this.getContentXMiddle(), this.getContentYMiddle() - font.lineHeight / 2, 0xFFFFFFFF);
            }

            @Override
            public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
                ProfileList.this.setSelected(this);
                if (isDoubleClick) {
                    ProfilesScreen.this.useSelected();
                }
                return true;
            }

            @Override
            public boolean keyPressed(KeyEvent event) {
                if (event.isSelection()) {
                    ProfileList.this.setSelected(this);
                    ProfilesScreen.this.useSelected();
                    return true;
                }
                return false;
            }
        }
    }
}
