package dev.osmii.multikey.gui;

import com.google.common.collect.ImmutableList;
import dev.osmii.multikey.api.KeySequence;
import dev.osmii.multikey.core.BindingManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;

final class BindingList extends ContainerObjectSelectionList<BindingList.Entry> {
    private static final int ROW_HEIGHT = 22;
    private static final int SMALL = 20;
    private static final int RESET_WIDTH = 36;
    private static final int GAP = 2;
    private static final int TRAILING = GAP + SMALL + GAP + SMALL + GAP + RESET_WIDTH;

    enum Filter {
        ALL, CONFLICTS, CHANGED, UNBOUND, ADVANCED;

        Component label() {
            return Component.translatable("multikey.filter." + this.name().toLowerCase(Locale.ROOT));
        }
    }

    private final MultiKeyScreen screen;
    private final BindingManager manager = BindingManager.get();
    private Map<KeyMapping, List<KeyMapping>> conflicts = Map.of();

    BindingList(MultiKeyScreen screen, Minecraft minecraft) {
        super(minecraft, screen.width, screen.layout.getContentHeight(), screen.layout.getHeaderHeight(), ROW_HEIGHT);
        this.screen = screen;
        this.centerListVertically = false;
    }

    @Override
    public int getRowWidth() {
        return Math.min(this.width - 24, MultiKeyScreen.CONTENT_WIDTH);
    }

    private int bindingWidth() {
        return Math.clamp(this.getRowWidth() - 4 - 120 - TRAILING, 90, 150);
    }

    void rebuild() {
        double scroll = this.scrollAmount();
        KeyMapping[] mappings = this.minecraft.options.keyMappings.clone();
        Arrays.sort(mappings);
        this.conflicts = new IdentityHashMap<>();
        for (KeyMapping a : mappings) {
            for (KeyMapping b : mappings) {
                if (BindingManager.collide(a, b)) {
                    this.conflicts.computeIfAbsent(a, k -> new ArrayList<>()).add(b);
                }
            }
        }

        Map<KeyMapping.Category, List<KeyMapping>> byCategory = new LinkedHashMap<>();
        String query = this.screen.searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        for (KeyMapping mapping : mappings) {
            List<KeyMapping> list = byCategory.computeIfAbsent(mapping.getCategory(), c -> new ArrayList<>());
            if (this.test(mapping) && matchesQuery(mapping, query)) {
                list.add(mapping);
            }
        }

        boolean narrowed = this.screen.filter != Filter.ALL || !query.isEmpty();
        this.clearEntries();
        byCategory.forEach((category, visible) -> {
            if (narrowed && visible.isEmpty()) {
                return;
            }
            String id = category.id().toString();
            boolean collapsed = this.manager.settings.collapsedCategories.contains(id) && !narrowed;
            this.addEntry(new CategoryEntry(category, id, collapsed), ROW_HEIGHT);
            if (!collapsed) {
                visible.forEach(mapping -> this.addEntry(new KeyEntry(mapping), this.rowIndices(mapping).size() * ROW_HEIGHT));
            }
        });
        this.setScrollAmount(scroll);
    }

    private boolean test(KeyMapping mapping) {
        List<KeySequence> bindings = this.manager.getBindings(mapping);
        return switch (this.screen.filter) {
            case ALL -> true;
            case CONFLICTS -> this.conflicts.containsKey(mapping);
            case CHANGED -> !this.manager.isDefault(mapping);
            case UNBOUND -> bindings.isEmpty();
            case ADVANCED -> bindings.size() > 1 || bindings.stream().anyMatch(s -> s.isChord() || s.first().hasModifiers());
        };
    }

    private static boolean matchesQuery(KeyMapping mapping, String query) {
        String bindings = BindingManager.displayName(mapping).getString().toLowerCase(Locale.ROOT);
        return Component.translatable(mapping.getName()).getString().toLowerCase(Locale.ROOT).contains(query)
            || mapping.getCategory().label().getString().toLowerCase(Locale.ROOT).contains(query)
            || bindings.contains(query)
            || bindings.replace(" ", "").contains(query.replace(" ", ""))
            || mapping.getName().toLowerCase(Locale.ROOT).contains(query);
    }

    private List<Integer> rowIndices(KeyMapping mapping) {
        int count = this.manager.getBindings(mapping).size();
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            indices.add(i);
        }
        if (count == 0 || this.screen.isRecording(mapping, MultiKeyScreen.NEW_BINDING)) {
            indices.add(MultiKeyScreen.NEW_BINDING);
        }
        return indices;
    }

    boolean anyCategoryExpanded() {
        Set<String> collapsed = this.manager.settings.collapsedCategories;
        return Arrays.stream(this.minecraft.options.keyMappings).anyMatch(mapping -> !collapsed.contains(mapping.getCategory().id().toString()));
    }

    void toggleCollapseAll() {
        Set<String> collapsed = this.manager.settings.collapsedCategories;
        if (this.anyCategoryExpanded()) {
            Arrays.stream(this.minecraft.options.keyMappings).forEach(mapping -> collapsed.add(mapping.getCategory().id().toString()));
        } else {
            collapsed.clear();
        }
        this.manager.saveSettings();
        this.screen.rebuildList();
    }

    void refreshLabels() {
        this.children().forEach(Entry::refresh);
    }

    abstract static class Entry extends ContainerObjectSelectionList.Entry<Entry> {
        void refresh() {
        }
    }

    final class CategoryEntry extends Entry {
        private final AbstractButton header;

        CategoryEntry(KeyMapping.Category category, String id, boolean collapsed) {
            Component label = Component.literal(collapsed ? "▶ " : "▼ ").append(category.label().copy().withStyle(ChatFormatting.BOLD));
            this.header = new AbstractButton(0, 0, 100, 18, label) {
                @Override
                public void onPress(InputWithModifiers input) {
                    Set<String> collapsedCategories = BindingList.this.manager.settings.collapsedCategories;
                    if (!collapsedCategories.remove(id)) {
                        collapsedCategories.add(id);
                    }
                    BindingList.this.manager.saveSettings();
                    BindingList.this.screen.rebuildList();
                }

                @Override
                protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                    if (this.isHoveredOrFocused()) {
                        graphics.fill(this.getX(), this.getY(), this.getRight(), this.getBottom(), 0x30FFFFFF);
                    }
                    Font font = BindingList.this.minecraft.font;
                    graphics.drawCenteredString(font, this.getMessage(), this.getX() + this.getWidth() / 2,
                        this.getY() + (this.getHeight() - font.lineHeight) / 2 + 1, 0xFFFFFFFF);
                }

                @Override
                protected void updateWidgetNarration(NarrationElementOutput output) {
                    this.defaultButtonNarrationText(output);
                }
            };
        }

        @Override
        public void renderContent(GuiGraphics graphics, int mouseX, int mouseY, boolean hovering, float partialTick) {
            this.header.setRectangle(this.getContentWidth(), ROW_HEIGHT - 4, this.getContentX(), this.getContentY());
            this.header.render(graphics, mouseX, mouseY, partialTick);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(this.header);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(this.header);
        }
    }

    final class KeyEntry extends Entry {
        private final KeyMapping mapping;
        private final Component name;
        private final List<KeySequence> bindings;
        private final List<Integer> indices;
        private final List<Button> bindingButtons = new ArrayList<>();
        private final List<Button> removeButtons = new ArrayList<>();
        private final boolean[] conflicting;
        private final Button addButton;
        private final Button resetButton;
        private final List<AbstractWidget> widgets = new ArrayList<>();

        KeyEntry(KeyMapping mapping) {
            this.mapping = mapping;
            this.name = Component.translatable(mapping.getName());
            this.bindings = BindingList.this.manager.getBindings(mapping);
            this.indices = BindingList.this.rowIndices(mapping);
            this.conflicting = new boolean[this.indices.size()];
            MultiKeyScreen screen = BindingList.this.screen;
            this.addButton = Button.builder(Component.literal("+"), b -> screen.startRecording(mapping, MultiKeyScreen.NEW_BINDING))
                .size(SMALL, 20)
                .createNarration(s -> Component.translatable("multikey.binding.add.narration", this.name))
                .build();
            this.addButton.active = this.bindings.size() < 16;
            this.resetButton = Button.builder(Component.translatable("controls.reset"), b -> BindingList.this.manager.resetBindings(mapping))
                .size(RESET_WIDTH, 20)
                .createNarration(s -> Component.translatable("narrator.controls.reset", this.name))
                .build();
            for (int index : this.indices) {
                boolean isNew = index == MultiKeyScreen.NEW_BINDING;
                Button button = new Button.Plain(0, 0, BindingList.this.bindingWidth(), 20, Component.empty(),
                    b -> screen.startRecording(mapping, index),
                    s -> isNew
                        ? Component.translatable("narrator.controls.unbound", this.name)
                        : Component.translatable("narrator.controls.bound", this.name, s.get())) {
                    @Override
                    protected boolean isValidClickButton(MouseButtonInfo buttonInfo) {
                        return buttonInfo.button() == 0 || buttonInfo.button() == 1;
                    }

                    @Override
                    public void onClick(MouseButtonEvent event, boolean isDoubleClick) {
                        if (event.button() == 1) {
                            screen.removeBinding(mapping, index);
                        } else {
                            super.onClick(event, isDoubleClick);
                        }
                    }
                };
                Button remove = Button.builder(Component.literal("✕"), b -> screen.removeBinding(mapping, index))
                    .size(SMALL, 20)
                    .createNarration(s -> Component.translatable("multikey.binding.remove.narration", this.name))
                    .build();
                remove.active = !isNew;
                this.bindingButtons.add(button);
                this.removeButtons.add(remove);
                this.widgets.add(button);
                this.widgets.add(remove);
                if (this.widgets.size() == 2) {
                    this.widgets.add(this.addButton);
                    this.widgets.add(this.resetButton);
                }
            }
            this.refresh();
        }

        @Override
        void refresh() {
            MultiKeyScreen screen = BindingList.this.screen;
            this.resetButton.active = !BindingList.this.manager.isDefault(this.mapping);
            for (int i = 0; i < this.bindingButtons.size(); i++) {
                Button button = this.bindingButtons.get(i);
                int index = this.indices.get(i);
                List<KeyMapping> others = index == MultiKeyScreen.NEW_BINDING ? List.of()
                    : BindingList.this.conflicts.getOrDefault(this.mapping, List.of()).stream()
                        .filter(other -> BindingManager.collide(other, this.bindings.get(index)))
                        .toList();
                this.conflicting[i] = !others.isEmpty();
                button.setTooltip(null);
                if (screen.isRecording(this.mapping, index)) {
                    button.setMessage(Component.literal("> ")
                        .append(screen.recordingPreview().withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE))
                        .append(" <")
                        .withStyle(ChatFormatting.YELLOW));
                } else if (index == MultiKeyScreen.NEW_BINDING) {
                    button.setMessage(Component.translatable("key.keyboard.unknown").withStyle(ChatFormatting.GRAY));
                } else if (others.isEmpty()) {
                    button.setMessage(BindingManager.displayName(this.mapping, this.bindings.get(index)));
                } else {
                    button.setMessage(Component.literal("[ ")
                        .append(BindingManager.displayName(this.mapping, this.bindings.get(index)).withStyle(ChatFormatting.WHITE))
                        .append(" ]")
                        .withStyle(ChatFormatting.YELLOW));
                    button.setTooltip(Tooltip.create(Component.translatable("controls.keybinds.duplicateKeybinds",
                        ComponentUtils.formatList(others, Component.literal(", "), other -> Component.translatable(other.getName())))));
                }
            }
        }

        @Override
        public void renderContent(GuiGraphics graphics, int mouseX, int mouseY, boolean hovering, float partialTick) {
            Font font = BindingList.this.minecraft.font;
            int y = this.getY() + 1;
            int bindingWidth = BindingList.this.bindingWidth();
            int bindingX = this.getContentRight() - bindingWidth - TRAILING;

            Component shown = this.name;
            int maxName = bindingX - this.getContentX() - 8;
            if (font.width(shown) > maxName) {
                shown = Component.literal(font.plainSubstrByWidth(shown.getString(), maxName - font.width("…")) + "…");
            }
            int nameColor = BindingList.this.conflicts.containsKey(this.mapping) ? 0xFFFFD966 : 0xFFFFFFFF;
            graphics.drawString(font, shown, this.getContentX(), y + (20 - font.lineHeight) / 2 + 1, nameColor);
            if (!BindingList.this.manager.isDefault(this.mapping)) {
                graphics.fill(this.getContentX() - 6, y + 2, this.getContentX() - 4, y + 18, 0xFF55AAFF);
            }

            for (int i = 0; i < this.bindingButtons.size(); i++) {
                int rowY = y + i * ROW_HEIGHT;
                this.bindingButtons.get(i).setPosition(bindingX, rowY);
                this.removeButtons.get(i).setPosition(bindingX + bindingWidth + GAP, rowY);
                if (this.conflicting[i]) {
                    graphics.fill(bindingX - 5, rowY + 1, bindingX - 2, rowY + 19, 0xFFFFFF00);
                }
            }
            this.addButton.setPosition(bindingX + bindingWidth + GAP + SMALL + GAP, y);
            this.resetButton.setPosition(bindingX + bindingWidth + GAP + (SMALL + GAP) * 2, y);
            this.widgets.forEach(widget -> widget.render(graphics, mouseX, mouseY, partialTick));
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return ImmutableList.copyOf(this.widgets);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return ImmutableList.copyOf(this.widgets);
        }
    }
}
