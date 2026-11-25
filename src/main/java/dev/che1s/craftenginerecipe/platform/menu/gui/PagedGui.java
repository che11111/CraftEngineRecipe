package dev.che1s.craftenginerecipe.platform.menu.gui;

import dev.che1s.craftenginerecipe.platform.menu.item.Item;
import dev.che1s.craftenginerecipe.platform.menu.item.ItemWrapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** 分页模型保留内容列表的惰性，不提前创建全部图标。 */
public final class PagedGui<T extends Item> extends Gui {
    private final List<T> content;
    private final List<Integer> contentSlots = new ArrayList<>();
    private final List<BiConsumer<Integer, Integer>> pageChanges;
    private int page;

    private PagedGui(Builder<T> builder) {
        super(builder.structure, builder.ingredients, builder.background);
        this.content = builder.content;
        this.pageChanges = List.copyOf(builder.pageChanges);
        for (int slot = 0; slot < this.getSize(); slot++) {
            if (builder.ingredients.get(this.structure[slot / this.width].charAt(slot % this.width))
                    == Markers.CONTENT_LIST_SLOT_HORIZONTAL) this.contentSlots.add(slot);
        }
    }
    public static Builder<Item> itemsBuilder() { return new Builder<>(); }
    public int getPage() { return this.page; }
    public int getPageCount() {
        return this.contentSlots.isEmpty() ? 1 : Math.max(1, (this.content.size() + this.contentSlots.size() - 1) / this.contentSlots.size());
    }
    public void setPage(int requested) {
        int next = Math.max(0, Math.min(requested, this.getPageCount() - 1));
        if (next == this.page) return;
        int previous = this.page;
        this.page = next;
        this.pageChanges.forEach(handler -> handler.accept(previous, next));
        this.changed();
    }
    @Override public SlotElement getSlotElement(int slot) {
        int position = this.contentSlots.indexOf(slot);
        if (position < 0) return super.getSlotElement(slot);
        int index = this.page * this.contentSlots.size() + position;
        return index < this.content.size() ? new SlotElement.Item(this.content.get(index)) : null;
    }

    public static final class Builder<T extends Item> {
        private String[] structure = {"XXXXXXXXX"};
        private final Map<Character, Object> ingredients = new LinkedHashMap<>();
        private List<T> content = List.of();
        private ItemWrapper background;
        private final List<Consumer<PagedGui<T>>> modifiers = new ArrayList<>();
        private final List<BiConsumer<Integer, Integer>> pageChanges = new ArrayList<>();
        public Builder<T> setStructure(String... structure) { this.structure = validate(structure); return this; }
        public Builder<T> addIngredient(char symbol, Object ingredient) { this.ingredients.put(symbol, ingredient); return this; }
        public Builder<T> setContent(List<T> content) { this.content = content == null ? List.of() : content; return this; }
        public Builder<T> setBackground(ItemWrapper background) { this.background = background; return this; }
        public Builder<T> addModifier(Consumer<PagedGui<T>> modifier) { this.modifiers.add(modifier); return this; }
        public Builder<T> addPageChangeHandler(BiConsumer<Integer, Integer> handler) { this.pageChanges.add(handler); return this; }
        public PagedGui<T> build() {
            PagedGui<T> gui = new PagedGui<>(this);
            this.modifiers.forEach(modifier -> modifier.accept(gui));
            return gui;
        }
    }
}
