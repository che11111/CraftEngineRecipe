package dev.che1s.craftenginerecipe.api;

import java.util.Objects;

public record RecipeWorkstation(String id, RecipeItem icon, String name, LocalizedText localizedText) {
    public RecipeWorkstation(String id, RecipeItem icon, String name) {
        this(id, icon, name, null);
    }

    public String localizedName(String locale) {
        String resolved = this.localizedText == null ? null : this.localizedText.resolve(locale);
        return resolved == null || resolved.isBlank() ? this.name : resolved;
    }

    public RecipeWorkstation {
        id = RecipeValidation.identifier(id, "workstation id");
        Objects.requireNonNull(icon, "workstation icon");
    }
}
