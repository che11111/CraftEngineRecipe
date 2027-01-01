package dev.che1s.craftenginerecipe.recipe.io;

import java.util.Set;

/** 解析和校验共用的配方文档键与槽位规则。 */
final class RecipeDocumentSchema {
    static final Set<String> LAYOUT_KEYS = Set.of("template", "type", "rows", "title", "workstation-slot",
            "information-slot", "previous-slot", "back-slot", "next-slot");
    static final Set<String> ITEM_KEYS = Set.of("provider", "id", "name", "lore");
    static final Set<String> INGREDIENT_KEYS =
            Set.of("provider", "id", "name", "lore", "item", "choices", "amount", "slot", "role", "query-recipe", "query-usage");
    static final Set<String> RESULT_KEYS =
            Set.of("provider", "id", "name", "lore", "item", "amount", "slot", "note", "query-recipe", "query-usage");

    private RecipeDocumentSchema() {
    }
}
