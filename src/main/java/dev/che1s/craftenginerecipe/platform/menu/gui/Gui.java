package dev.che1s.craftenginerecipe.platform.menu.gui;

import dev.che1s.craftenginerecipe.platform.menu.item.Item;
import dev.che1s.craftenginerecipe.platform.menu.item.ItemWrapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** 菜单网格模型；由不同平台后端负责呈现与交互。 */
public class Gui {
    protected final String[] structure;
    protected final int width;
    protected final SlotElement[] slots;
    protected final ItemWrapper background;
    private final Map<Integer, Mounted> mounted = new HashMap<>();
    private final List<Runnable> changes = new CopyOnWriteArrayList<>();
    private final List<IntConsumer> slotChanges = new CopyOnWriteArrayList<>();

    protected Gui(String[] structure, Map<Character, Object> ingredients, ItemWrapper background) {
        this.structure = validate(structure);
        this.width = structure[0].length();
        this.slots = new SlotElement[this.width * structure.length];
        this.background = background;
        for (int slot = 0; slot < this.slots.length; slot++) {
            Object ingredient = ingredients.get(structure[slot / this.width].charAt(slot % this.width));
            if (ingredient instanceof Item item) this.slots[slot] = new SlotElement.Item(item);
        }
    }

    public static Builder builder() { return new Builder(); }
    public int getSize() { return this.slots.length; }
    public int getWidth() { return this.width; }
    public int getHeight() { return this.structure.length; }
    public SlotElement getSlotElement(int slot) {
        if (slot < 0 || slot >= this.slots.length) return null;
        Mounted child = this.mounted.get(slot);
        return child == null ? this.slots[slot] : child.gui().getSlotElement(child.slot());
    }
    public Gui context(int slot) {
        Mounted child = this.mounted.get(slot);
        return child == null ? this : child.gui().context(child.slot());
    }
    public void setSlotElement(int slot, SlotElement element) {
        if (slot < 0 || slot >= this.slots.length) throw new IndexOutOfBoundsException(slot);
        this.mounted.remove(slot);
        this.slots[slot] = element;
        this.changed(slot);
    }
    public ItemWrapper background() { return this.background; }
    public void onChange(Runnable action) { this.changes.add(action); }
    public void removeChangeHandler(Runnable action) { this.changes.remove(action); }
    public void onSlotChange(IntConsumer action) { this.slotChanges.add(action); }
    public void removeSlotChangeHandler(IntConsumer action) { this.slotChanges.remove(action); }
    protected void changed() { this.changed(-1); }
    protected void changed(int slot) {
        this.changes.forEach(Runnable::run);
        this.slotChanges.forEach(handler -> handler.accept(slot));
    }

    /** 子页面保持引用关系，动画更新后可刷新同一只读窗口。 */
    public Runnable mount(Gui child, int... destinations) {
        if (child == null) return () -> {};
        for (int source = 0; source < Math.min(child.getSize(), destinations.length); source++) {
            int destination = destinations[source];
            if (destination >= 0 && destination < this.getSize()) this.mounted.put(destination, new Mounted(child, source));
        }
        int[] mapping = destinations.clone();
        IntConsumer listener = source -> {
            if (source < 0) this.changed();
            else if (source < mapping.length && mapping[source] >= 0 && mapping[source] < this.getSize()) {
                this.changed(mapping[source]);
            }
        };
        child.onSlotChange(listener);
        this.changed();
        return () -> child.removeSlotChangeHandler(listener);
    }

    private record Mounted(Gui gui, int slot) { }

    static String[] validate(String[] structure) {
        if (structure == null || structure.length == 0 || structure.length > 6) throw new IllegalArgumentException("菜单高度必须为 1 到 6 行");
        int width = structure[0].length();
        if (width < 1 || width > 9) throw new IllegalArgumentException("菜单宽度必须为 1 到 9 格");
        for (String row : structure) if (row.length() != width) throw new IllegalArgumentException("菜单每行必须等宽");
        return structure.clone();
    }

    public static final class Builder {
        private String[] structure = {"#########"};
        private final Map<Character, Object> ingredients = new LinkedHashMap<>();
        private final List<Consumer<Gui>> modifiers = new ArrayList<>();
        private ItemWrapper background;
        public Builder setStructure(String... structure) { this.structure = validate(structure); return this; }
        public Builder addIngredient(char symbol, Object item) { this.ingredients.put(symbol, item); return this; }
        public Builder setBackground(ItemWrapper background) { this.background = background; return this; }
        public Builder addModifier(Consumer<Gui> modifier) { this.modifiers.add(modifier); return this; }
        public Gui build() {
            Gui gui = new Gui(this.structure, this.ingredients, this.background);
            this.modifiers.forEach(modifier -> modifier.accept(gui));
            return gui;
        }
    }
}
