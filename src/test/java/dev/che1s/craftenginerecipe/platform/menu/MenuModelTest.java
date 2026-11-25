package dev.che1s.craftenginerecipe.platform.menu;

import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;
import dev.che1s.craftenginerecipe.platform.menu.gui.Markers;
import dev.che1s.craftenginerecipe.platform.menu.gui.PagedGui;
import dev.che1s.craftenginerecipe.platform.menu.gui.SlotElement;
import dev.che1s.craftenginerecipe.platform.menu.item.Item;
import dev.che1s.craftenginerecipe.platform.menu.item.BoundItem;
import dev.che1s.craftenginerecipe.platform.menu.window.FurnaceWindow;
import dev.che1s.craftenginerecipe.platform.menu.window.Window;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.AbstractList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class MenuModelTest {
    @Test
    void pagesKeepTheirContentLazyAndClampTheRequestedPage() {
        AtomicInteger requested = new AtomicInteger();
        List<Item> content = new AbstractList<>() {
            @Override public Item get(int index) { requested.incrementAndGet(); return Item.builder().build(); }
            @Override public int size() { return 7; }
        };
        AtomicInteger changes = new AtomicInteger();
        PagedGui<Item> gui = PagedGui.itemsBuilder().setStructure("XXN")
                .addIngredient('X', Markers.CONTENT_LIST_SLOT_HORIZONTAL).setContent(content)
                .addPageChangeHandler((before, after) -> changes.incrementAndGet()).build();
        assertEquals(0, requested.get());
        assertEquals(4, gui.getPageCount());
        assertInstanceOf(SlotElement.Item.class, gui.getSlotElement(0));
        assertEquals(1, requested.get());
        gui.setPage(999);
        assertEquals(3, gui.getPage());
        assertInstanceOf(SlotElement.Item.class, gui.getSlotElement(0));
        assertNull(gui.getSlotElement(1));
        assertEquals(2, requested.get());
        gui.setPage(3);
        assertEquals(1, changes.get());
    }

    @Test
    void sharedBoundButtonsResolveTheirOwnPageInsteadOfTheLastBoundPage() {
        AtomicReference<Gui> clicked = new AtomicReference<>();
        Item button = BoundItem.pagedBuilder().addClickHandler((item, gui, event) -> clicked.set(gui)).build();
        var first = PagedGui.itemsBuilder().setStructure("N").addIngredient('N', button).build();
        var second = PagedGui.itemsBuilder().setStructure("N").addIngredient('N', button).build();
        button.handleClick(ClickType.LEFT, null, new ClickEvent(null, ClickType.LEFT, null, first));
        assertSame(first, clicked.get());
        button.handleClick(ClickType.LEFT, null, new ClickEvent(null, ClickType.LEFT, null, second));
        assertSame(second, clicked.get());
    }


    @Test
    void workstationModelsRetainSectionsAndProgressForBothBackends() {
        Player viewer = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> null);
        Gui input = Gui.builder().setStructure("XX").build();
        Gui result = Gui.builder().setStructure("R").build();
        FurnaceWindow window = FurnaceWindow.builder().setViewer(viewer).setInputGui(input).setResultGui(result)
                .setCookProgress(0.5).setBurnProgress(0.75).build();
        assertEquals(Window.Type.FURNACE, window.type());
        assertSame(input, window.gui(Window.Section.INPUT));
        assertSame(result, window.gui(Window.Section.RESULT));
        assertEquals(0.5, window.cookProgress());
        assertEquals(0.75, window.burnProgress());
    }

    @Test
    void mountedSubscriptionsCanBeDetachedWithoutLosingChildContext() {
        Gui child = Gui.builder().setStructure("X").build();
        Gui parent = Gui.builder().setStructure("XXX").build();
        Runnable detach = parent.mount(child, 1);
        AtomicInteger changes = new AtomicInteger();
        parent.onSlotChange(slot -> { assertEquals(1, slot); changes.incrementAndGet(); });
        child.setSlotElement(0, new SlotElement.Item(Item.EMPTY));
        assertEquals(1, changes.get());
        assertSame(child, parent.context(1));
        detach.run();
        child.setSlotElement(0, null);
        assertEquals(1, changes.get());
    }
}
