package dev.che1s.craftenginerecipe.platform.menu.item;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import dev.che1s.craftenginerecipe.platform.menu.ClickEvent;
import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;
import dev.che1s.craftenginerecipe.platform.menu.gui.PagedGui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/** 回调通过事件所属页面绑定，避免多个窗口共享可变绑定状态。 */
public final class BoundItem {
    private BoundItem() { }
    public static Builder<Gui> builder() { return new Builder<>(); }
    public static Builder<PagedGui<Item>> pagedBuilder() { return new Builder<>(); }

    @FunctionalInterface
    public interface Handler<G extends Gui> { void accept(Item item, G gui, ClickEvent click); }

    public static final class Builder<G extends Gui> {
        private BiFunction<Player, G, ItemWrapper> provider = (player, gui) -> new ItemWrapper(null);
        private final List<Handler<G>> handlers = new ArrayList<>();
        public Builder<G> setItemProvider(ItemStack stack) { return this.setItemProvider(new ItemWrapper(stack)); }
        public Builder<G> setItemProvider(ItemWrapper wrapper) { this.provider = (player, gui) -> wrapper; return this; }
        public Builder<G> setItemProvider(BiFunction<Player, G, ItemWrapper> provider) { this.provider = provider; return this; }
        public Builder<G> addClickHandler(Handler<G> handler) { this.handlers.add(handler); return this; }
        @SuppressWarnings("unchecked")
        public Item build() {
            List<BiConsumer<Item, ClickEvent>> clicks = this.handlers.stream()
                    .<BiConsumer<Item, ClickEvent>>map(handler -> (item, event) ->
                            handler.accept(item, (G) event.gui(), event)).toList();
            return new Item((player, gui) -> this.provider.apply(player, (G) gui), clicks);
        }
    }
}
