package dev.osmii.multikey.gui;

import com.google.common.collect.ImmutableList;
import dev.osmii.multikey.api.KeySequence;
import dev.osmii.multikey.core.BindingManager;
import dev.osmii.multikey.core.BindingNames;
import dev.osmii.multikey.core.Conflicts;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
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
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

final class BindingList extends ContainerObjectSelectionList<BindingList.Entry> {
    static final int ROW_HEIGHT = 22;
    private static final int SMALL = 20;
    private static final int RESET_WIDTH = 36;
    private static final int GAP = 2;
    private static final int TRAILING = GAP + SMALL + GAP + SMALL + GAP + RESET_WIDTH;
    private static final int MAX_BINDINGS = 16;

    private final MultiKeyScreen screen;
    private Conflicts conflicts = Conflicts.compute(List.of());

    BindingList(MultiKeyScreen screen, Minecraft minecraft) {
        super(minecraft, screen.width, screen.layout.getContentHeight(), screen.layout.getHeaderHeight(), ROW_HEIGHT);
        this.screen = screen;
        this.centerListVertically = false;
    }

    @Override
    public int getRowWidth() {
        return Math.min(this.width - 24, MultiKeyScreen.CONTENT_WIDTH);
    }

    /** Width of the binding buttons: as wide as possible while leaving room for the control's name. */
    int bindingWidth() {
        return Math.clamp(this.getRowWidth() - 4 - 120 - TRAILING, 90, 150);
    }

    void rebuild() {
        double scroll = this.scrollAmount();
        KeyMapping[] mappings = this.minecraft.options.keyMappings.clone();
        Arrays.sort(mappings);
        this.conflicts = Conflicts.compute(Arrays.asList(mappings));

        Map<KeyMapping.Category, List<KeyMapping>> byCategory = new LinkedHashMap<>();
        String query = this.screen.searchText().trim().toLowerCase(Locale.ROOT);
        BindingFilter filter = this.screen.filter();
        for (KeyMapping mapping : mappings) {
            List<KeyMapping> list = byCategory.computeIfAbsent(mapping.getCategory(), c -> new ArrayList<>());
            if (filter.test(mapping, this.conflicts) && matchesQuery(mapping, query)) {
                list.add(mapping);
            }
        }

        boolean narrowed = filter != BindingFilter.ALL || !query.isEmpty();
        Set<String> collapsed = BindingManager.get().settings().collapsedCategories;
        this.clearEntries();
        for (Map.Entry<KeyMapping.Category, List<KeyMapping>> group : byCategory.entrySet()) {
            List<KeyMapping> visible = group.getValue();
            if (narrowed && visible.isEmpty()) {
                continue;
            }
            String id = categoryId(group.getKey());
            boolean isCollapsed = collapsed.contains(id) && !narrowed;
            this.addEntry(new CategoryEntry(group.getKey(), id, isCollapsed), ROW_HEIGHT);
            if (!isCollapsed) {
                for (KeyMapping mapping : visible) {
                    this.addEntry(new KeyEntry(mapping), this.rowIndices(mapping).size() * ROW_HEIGHT);
                }
            }
        }
        this.setScrollAmount(scroll);
    }

    private static boolean matchesQuery(KeyMapping mapping, String query) {
        if (query.isEmpty()) {
            return true;
        }
        String name = Component.translatable(mapping.getName()).getString().toLowerCase(Locale.ROOT);
        String category = mapping.getCategory().label().getString().toLowerCase(Locale.ROOT);
        String bindings = BindingNames.all(mapping).getString().toLowerCase(Locale.ROOT);
        String compactBindings = bindings.replace(" ", "");
        return name.contains(query) || category.contains(query) || bindings.contains(query)
            || compactBindings.contains(query.replace(" ", "")) || mapping.getName().toLowerCase(Locale.ROOT).contains(query);
    }

    /** Binding indices shown as rows for a mapping, possibly ending with {@link MultiKeyScreen#NEW_BINDING}. */
    private List<Integer> rowIndices(KeyMapping mapping) {
        int count = BindingManager.get().getBindings(mapping).size();
        List<Integer> indices = new ArrayList<>(count + 1);
        for (int i = 0; i < count; i++) {
            indices.add(i);
        }
        if (count == 0 || this.screen.isRecording(mapping, MultiKeyScreen.NEW_BINDING)) {
            indices.add(MultiKeyScreen.NEW_BINDING);
        }
        return indices;
    }

    private static String categoryId(KeyMapping.Category category) {
        return category.id().toString();
    }

    boolean anyCategoryExpanded() {
        Set<String> collapsed = BindingManager.get().settings().collapsedCategories;
        for (KeyMapping mapping : this.minecraft.options.keyMappings) {
            if (!collapsed.contains(categoryId(mapping.getCategory()))) {
                return true;
            }
        }
        return false;
    }

    private void toggleCategory(String id) {
        Set<String> collapsed = BindingManager.get().settings().collapsedCategories;
        if (!collapsed.remove(id)) {
            collapsed.add(id);
        }
        BindingManager.get().saveSettings();
        this.screen.rebuildList();
    }

    void toggleCollapseAll() {
        Set<String> collapsed = BindingManager.get().settings().collapsedCategories;
        if (this.anyCategoryExpanded()) {
            for (KeyMapping mapping : this.minecraft.options.keyMappings) {
                collapsed.add(categoryId(mapping.getCategory()));
            }
        } else {
            collapsed.clear();
        }
        BindingManager.get().saveSettings();
        this.screen.rebuildList();
    }

    void refreshLabels() {
        for (Entry entry : this.children()) {
            entry.refresh();
        }
    }

    abstract static class Entry extends ContainerObjectSelectionList.Entry<Entry> {
        void refresh() {
        }
    }

    final class CategoryEntry extends Entry {
        private final CategoryHeader header;

        CategoryEntry(KeyMapping.Category category, String id, boolean collapsed) {
            MutableComponent label = Component.literal(collapsed ? "▶ " : "▼ ").append(category.label().copy().withStyle(ChatFormatting.BOLD));
            this.header = new CategoryHeader(label, () -> BindingList.this.toggleCategory(id));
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

    static final class CategoryHeader extends AbstractButton {
        private final Runnable onPress;

        CategoryHeader(Component message, Runnable onPress) {
            super(0, 0, 100, 18, message);
            this.onPress = onPress;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            this.onPress.run();
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (this.isHoveredOrFocused()) {
                graphics.fill(this.getX(), this.getY(), this.getRight(), this.getBottom(), 0x30FFFFFF);
            }
            var font = Minecraft.getInstance().font;
            graphics.drawCenteredString(font, this.getMessage(), this.getX() + this.getWidth() / 2,
                this.getY() + (this.getHeight() - font.lineHeight) / 2 + 1, 0xFFFFFFFF);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            this.defaultButtonNarrationText(output);
        }
    }

    final class KeyEntry extends Entry {
        private final KeyMapping mapping;
        private final Component name;
        private final List<KeySequence> bindings;
        private final List<Integer> indices;
        private final List<BindingButton> bindingButtons = new ArrayList<>();
        private final List<Button> removeButtons = new ArrayList<>();
        private final boolean[] conflicting;
        private final Button addButton;
        private final Button resetButton;
        private final List<AbstractWidget> widgets = new ArrayList<>();

        KeyEntry(KeyMapping mapping) {
            this.mapping = mapping;
            this.name = Component.translatable(mapping.getName());
            this.bindings = BindingManager.get().getBindings(mapping);
            MultiKeyScreen screen = BindingList.this.screen;

            this.indices = BindingList.this.rowIndices(mapping);
            this.conflicting = new boolean[this.indices.size()];
            for (int index : this.indices) {
                boolean isNew = index == MultiKeyScreen.NEW_BINDING;
                BindingButton button = new BindingButton(BindingList.this.bindingWidth(), Component.empty(),
                    b -> screen.startRecording(mapping, index),
                    () -> screen.removeBinding(mapping, index),
                    s -> isNew
                        ? Component.translatable("narrator.controls.unbound", this.name)
                        : Component.translatable("narrator.controls.bound", this.name, s.get()));
                this.bindingButtons.add(button);
                Button remove = Button.builder(Component.literal("✕"), b -> screen.removeBinding(mapping, index))
                    .size(SMALL, 20)
                    .createNarration(s -> Component.translatable("multikey.binding.remove.narration", this.name))
                    .build();
                remove.active = !isNew;
                this.removeButtons.add(remove);
            }
            this.addButton = Button.builder(Component.literal("+"), b -> screen.startRecording(mapping, MultiKeyScreen.NEW_BINDING))
                .size(SMALL, 20)
                .createNarration(s -> Component.translatable("multikey.binding.add.narration", this.name))
                .build();
            this.addButton.active = this.bindings.size() < MAX_BINDINGS;
            this.resetButton = Button.builder(Component.translatable("controls.reset"), b -> BindingManager.get().resetBindings(mapping))
                .size(RESET_WIDTH, 20)
                .createNarration(s -> Component.translatable("narrator.controls.reset", this.name))
                .build();

            for (int i = 0; i < this.indices.size(); i++) {
                this.widgets.add(this.bindingButtons.get(i));
                this.widgets.add(this.removeButtons.get(i));
                if (i == 0) {
                    this.widgets.add(this.addButton);
                    this.widgets.add(this.resetButton);
                }
            }
            this.refresh();
        }

        @Override
        void refresh() {
            MultiKeyScreen screen = BindingList.this.screen;
            this.resetButton.active = !BindingManager.get().isDefault(this.mapping);
            for (int i = 0; i < this.bindingButtons.size(); i++) {
                BindingButton button = this.bindingButtons.get(i);
                int index = this.indices.get(i);
                List<KeyMapping> others = index == MultiKeyScreen.NEW_BINDING
                    ? List.of()
                    : BindingList.this.conflicts.collidingWith(this.mapping, this.bindings.get(index));
                this.conflicting[i] = !others.isEmpty();
                if (screen.isRecording(this.mapping, index)) {
                    button.setMessage(Component.literal("> ")
                        .append(screen.recordingPreview().copy().withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE))
                        .append(" <")
                        .withStyle(ChatFormatting.YELLOW));
                    button.setTooltip(null);
                    continue;
                }
                if (index == MultiKeyScreen.NEW_BINDING) {
                    button.setMessage(Component.translatable("key.keyboard.unknown").withStyle(ChatFormatting.GRAY));
                    button.setTooltip(null);
                    continue;
                }
                KeySequence sequence = this.bindings.get(index);
                MutableComponent label = BindingNames.of(this.mapping, sequence);
                Tooltip tooltip = null;
                if (!others.isEmpty()) {
                    MutableComponent names = Component.empty();
                    for (int j = 0; j < others.size(); j++) {
                        if (j > 0) {
                            names.append(", ");
                        }
                        names.append(Component.translatable(others.get(j).getName()));
                    }
                    label = Component.literal("[ ").append(label.withStyle(ChatFormatting.WHITE)).append(" ]").withStyle(ChatFormatting.YELLOW);
                    tooltip = Tooltip.create(Component.translatable("controls.keybinds.duplicateKeybinds", names));
                }
                button.setMessage(label);
                button.setTooltip(tooltip);
            }
        }

        @Override
        public void renderContent(GuiGraphics graphics, int mouseX, int mouseY, boolean hovering, float partialTick) {
            var font = BindingList.this.minecraft.font;
            int right = this.getContentRight();
            int y = this.getY() + 1;
            int bindingWidth = BindingList.this.bindingWidth();
            int bindingX = right - bindingWidth - TRAILING;

            int nameColor = BindingList.this.conflicts.has(this.mapping) ? 0xFFFFD966 : 0xFFFFFFFF;
            Component shown = this.name;
            int maxName = bindingX - this.getContentX() - 8;
            if (font.width(shown) > maxName) {
                shown = Component.literal(font.plainSubstrByWidth(shown.getString(), maxName - font.width("…")) + "…");
            }
            graphics.drawString(font, shown, this.getContentX(), y + (20 - font.lineHeight) / 2 + 1, nameColor);
            if (!BindingManager.get().isDefault(this.mapping)) {
                graphics.fill(this.getContentX() - 6, y + 2, this.getContentX() - 4, y + 18, 0xFF55AAFF);
            }

            for (int i = 0; i < this.bindingButtons.size(); i++) {
                int rowY = y + i * ROW_HEIGHT;
                BindingButton button = this.bindingButtons.get(i);
                button.setPosition(bindingX, rowY);
                button.render(graphics, mouseX, mouseY, partialTick);
                Button remove = this.removeButtons.get(i);
                remove.setPosition(bindingX + bindingWidth + GAP, rowY);
                remove.render(graphics, mouseX, mouseY, partialTick);
                if (i == 0) {
                    this.addButton.setPosition(bindingX + bindingWidth + GAP + SMALL + GAP, rowY);
                    this.addButton.render(graphics, mouseX, mouseY, partialTick);
                    this.resetButton.setPosition(bindingX + bindingWidth + GAP + (SMALL + GAP) * 2, rowY);
                    this.resetButton.render(graphics, mouseX, mouseY, partialTick);
                }
                if (this.conflicting[i]) {
                    graphics.fill(bindingX - 5, rowY + 1, bindingX - 2, rowY + 19, 0xFFFFFF00);
                }
            }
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
