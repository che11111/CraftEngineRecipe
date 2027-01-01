package dev.che1s.craftenginerecipe.api;

import java.util.Objects;

public record RecipeWorkstation(String id, RecipeItem icon, String name, LocalizedText localizedText,
                                RecipeItem displayIcon, QueryPolicy query) {
    public RecipeWorkstation(String id, RecipeItem icon, String name, LocalizedText localizedText, RecipeItem displayIcon) {
        this(id, icon, name, localizedText, displayIcon, QueryPolicy.BOTH);
    }

    public RecipeWorkstation withQuery(QueryPolicy policy) {
        return new RecipeWorkstation(id, icon, name, localizedText, displayIcon, policy);
    }

    public RecipeWorkstation withId(String directoryId) {
        return id.equals(directoryId) ? this : new RecipeWorkstation(directoryId, icon, name, localizedText, displayIcon, query);
    }

    public RecipeWorkstation(String id, RecipeItem icon, String name) {
        this(id, icon, name, null, null);
    }

    public RecipeWorkstation(String id, RecipeItem icon, String name, LocalizedText localizedText) {
        this(id, icon, name, localizedText, null);
    }

    /** 配方页面使用专属展示图标；目录、列表和导出身份仍使用基础 icon。 */
    public RecipeItem recipeIcon() {
        return this.displayIcon == null ? this.icon : this.displayIcon;
    }

    public String localizedName(String locale) {
        String resolved = this.localizedText == null ? null : this.localizedText.resolve(locale);
        return resolved == null || resolved.isBlank() ? this.name : resolved;
    }

    public RecipeWorkstation {
        Objects.requireNonNull(query, "query");
        if (id != null && id.startsWith("cer-station:"))
            RecipeValidation.identifier(CerAddress.parse(id, CerAddress.Kind.STATION).id(), "workstation id");
        else id = RecipeValidation.identifier(id, "workstation id");
        Objects.requireNonNull(icon, "workstation icon");
    }
}
