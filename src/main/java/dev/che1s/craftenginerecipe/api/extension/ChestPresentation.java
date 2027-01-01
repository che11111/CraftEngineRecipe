package dev.che1s.craftenginerecipe.api.extension;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import java.util.Objects;

/** 工作站专用箱子布局。界面字形与对应槽位一同选择。 */
public record ChestPresentation(DisplayRecipe recipe, String background, String informationItemModel) {
    /** 使用布局或服务器配置的默认说明按钮模型。 */
    public ChestPresentation(DisplayRecipe recipe, String background) {
        this(recipe, background, null);
    }

    public ChestPresentation {
        Objects.requireNonNull(recipe, "recipe");
        Objects.requireNonNull(background, "background");
        if (informationItemModel != null && informationItemModel.isBlank()) informationItemModel = null;
    }
}
