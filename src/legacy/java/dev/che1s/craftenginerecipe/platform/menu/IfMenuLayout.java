package dev.che1s.craftenginerecipe.platform.menu;

import dev.che1s.craftenginerecipe.platform.menu.gui.Gui;
import dev.che1s.craftenginerecipe.platform.menu.window.Window;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import static dev.che1s.craftenginerecipe.platform.menu.window.Window.Section.*;

/** 将业务页面槽位映射到原生容器，既不修改玩家背包也不改变业务模型。 */
final class IfMenuLayout {
    record Cell(Gui gui, int slot) { }

    private final Window.Type type;
    private final Cell[] cells;
    private final int resultSlot;

    private IfMenuLayout(Window.Type type, int size, int resultSlot) {
        this.type = type;
        this.cells = new Cell[size];
        this.resultSlot = resultSlot;
    }

    static IfMenuLayout create(Window window) {
        IfMenuLayout layout;
        switch (window.type()) {
            case CHEST -> {
                Gui gui = window.getUpperGui();
                int size = Math.max(9, ((gui.getSize() + 8) / 9) * 9);
                if (size > 54) throw new IllegalArgumentException("箱子菜单不能超过 54 格");
                layout = new IfMenuLayout(Window.Type.CHEST, size, -1);
                for (int slot = 0; slot < gui.getSize(); slot++) layout.bind(slot, gui, slot);
            }
            case CRAFTING -> {
                layout = new IfMenuLayout(Window.Type.CRAFTING, 10, 0);
                for (int slot = 0; slot < 9; slot++) layout.bind(slot + 1, window.gui(CRAFTING), slot);
                layout.bind(0, window.gui(RESULT), 0);
            }
            case FURNACE -> {
                layout = new IfMenuLayout(Window.Type.FURNACE, 3, 2);
                layout.bind(0, window.gui(INPUT), 0);
                layout.bind(1, window.gui(INPUT), 1);
                layout.bind(2, window.gui(RESULT), 0);
            }
            case SMITHING -> {
                layout = new IfMenuLayout(Window.Type.SMITHING, 4, 3);
                for (int slot = 0; slot < 4; slot++) layout.bind(slot, window.gui(UPPER), slot);
            }
            case STONECUTTER -> {
                layout = new IfMenuLayout(Window.Type.STONECUTTER, 2, 1);
                layout.bind(0, window.gui(UPPER), 0);
                // 现有业务把当前产物放在按钮页面首格，原生容器直接显示到结果槽。
                layout.bind(1, window.gui(BUTTONS), 0);
            }
            case BREWING -> {
                layout = new IfMenuLayout(Window.Type.BREWING, 5, -1);
                for (int slot = 0; slot < 3; slot++) layout.bind(slot, window.gui(RESULT), slot);
                layout.bind(3, window.gui(INPUT), 0);
                layout.bind(4, window.gui(FUEL), 0);
            }
            default -> throw new IllegalArgumentException("不支持的菜单类型：" + window.type());
        }
        return layout;
    }

    private void bind(int destination, Gui gui, int source) {
        if (gui != null && source >= 0 && source < gui.getSize()) this.cells[destination] = new Cell(gui, source);
    }
    Window.Type type() { return this.type; }
    int size() { return this.cells.length; }
    int resultSlot() { return this.resultSlot; }
    Cell cell(int slot) { return slot < 0 || slot >= this.cells.length ? null : this.cells[slot]; }
    Set<Gui> sources() {
        Set<Gui> sources = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Cell cell : this.cells) if (cell != null) sources.add(cell.gui());
        return sources;
    }
}
