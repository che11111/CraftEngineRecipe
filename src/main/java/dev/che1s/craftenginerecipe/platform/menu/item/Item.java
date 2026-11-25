package dev.che1s.craftenginerecipe.platform.menu.item;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import dev.che1s.craftenginerecipe.platform.menu.ClickEvent;
import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

/** CER 菜单物品模型，渲染和点击均不依赖具体菜单库。 */
public class Item {
    public static final Item EMPTY = new Item((player, gui) -> new ItemWrapper(null), List.of());
    private final BiFunction<Player, Gui, ItemWrapper> provider;
    private final List<BiConsumer<Item, ClickEvent>> clicks;

    protected Item(BiFunction<Player, Gui, ItemWrapper> provider, List<BiConsumer<Item, ClickEvent>> clicks) {
        this.provider = provider;
        this.clicks = List.copyOf(clicks);
    }

    public static Builder builder() { return new Builder(); }
    public static Item simple(ItemStack stack) { return builder().setItemProvider(stack).build(); }
    public static Item simple(ItemWrapper provider) { return builder().setItemProvider(provider).build(); }
    public ItemWrapper getItemProvider(Player player) { return this.provider.apply(player, null); }
    public ItemStack render(Player player, Gui gui) {
        ItemWrapper value = this.provider.apply(player, gui);
        return value == null ? null : value.get();
    }
    public void handleClick(ClickType type, Player player, ClickEvent event) {
        for (var handler : this.clicks) handler.accept(this, event);
    }

    public static final class Builder {
        private BiFunction<Player, Gui, ItemWrapper> provider = (player, gui) -> new ItemWrapper(null);
        private final List<BiConsumer<Item, ClickEvent>> clicks = new ArrayList<>();
        public Builder setItemProvider(ItemStack stack) { return this.setItemProvider(new ItemWrapper(stack)); }
        public Builder setItemProvider(ItemWrapper wrapper) {
            this.provider = (player, gui) -> wrapper;
            return this;
        }
        public Builder setItemProvider(Function<Player, ItemWrapper> provider) {
            this.provider = (player, gui) -> provider.apply(player);
            return this;
        }
        public Builder addClickHandler(Consumer<ClickEvent> click) {
            this.clicks.add((item, event) -> click.accept(event));
            return this;
        }
        public Builder addClickHandler(BiConsumer<Item, ClickEvent> click) { this.clicks.add(click); return this; }
        public Item build() { return new Item(this.provider, this.clicks); }
    }
}
