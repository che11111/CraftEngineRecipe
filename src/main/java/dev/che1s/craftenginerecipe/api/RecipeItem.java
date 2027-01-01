package dev.che1s.craftenginerecipe.api;

import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** 物品身份及可选的显示覆盖信息。显示覆盖和图标均不会改变物品身份。 */
public record RecipeItem(String provider, String id, ItemStack icon, String name, List<String> lore,
                         Map<String, String> localizedNames, List<LocalizedText> localizedLore) {
    public RecipeItem(String provider, String id, ItemStack icon, String name, List<String> lore) {
        this(provider, id, icon, name, lore, Map.of(), List.of());
    }

    /** 保留现有扩展构造器，同时允许 API 说明文字延迟本地化。 */
    public RecipeItem(String provider, String id, ItemStack icon, String name, List<String> lore,
                      Map<String, String> localizedNames) {
        this(provider, id, icon, name, lore, localizedNames, List.of());
    }

    public RecipeItem {
        provider = RecipeValidation.provider(provider);
        if (id == null || id.isBlank() || id.chars().anyMatch(character -> Character.isWhitespace(character)
                || Character.isSpaceChar(character) || Character.isISOControl(character))) {
            throw new IllegalArgumentException("item id must be nonempty and contain no whitespace");
        }
        if (provider.equals("minecraft") || provider.equals("craftengine")) {
            RecipeValidation.identifier(id, "item id");
            if (provider.equals("minecraft") && !id.startsWith("minecraft:")) {
                throw new IllegalArgumentException("minecraft provider requires a minecraft: item id");
            }
        }
        if (icon != null && (provider.equals("minecraft") || provider.equals("craftengine"))) {
            if (id.equals("minecraft:player_head")) {
                String head = VanillaHead.itemId(icon);
                if (head != null) id = head;
            } else if (VanillaEnchantedBook.MATERIAL.equals(id)) {
                String book = VanillaEnchantedBook.itemId(icon);
                if (book != null) id = book;
            } else if (VanillaPotion.isBottle(id) && id.equals(icon.getType().getKey().toString())) {
                String potion = VanillaPotion.itemId(icon);
                if (potion != null) id = potion;
            }
        }
        icon = icon == null ? null : icon.clone();
        // null 会保留来源 lore；空列表会显式清除 lore。
        lore = lore == null ? null : List.copyOf(lore);
        if (localizedNames == null || localizedNames.isEmpty()) localizedNames = Map.of();
        else {
            Map<String, String> copy = new LinkedHashMap<>();
            localizedNames.forEach((locale, value) -> copy.put(Objects.requireNonNull(locale), Objects.requireNonNull(value)));
            localizedNames = Collections.unmodifiableMap(copy);
        }
        localizedLore = localizedLore == null ? List.of() : List.copyOf(localizedLore);
    }

    @Override
    public ItemStack icon() { return this.icon == null ? null : this.icon.clone(); }

    public boolean hasIcon() { return this.icon != null; }

    /** 按查看者的语言解析，同时保留其他语言的翻译。 */
    public String localizedName(String locale) {
        if (this.localizedNames.isEmpty()) return this.name;
        String resolved = LocalizedText.resolveTranslations(this.localizedNames, locale);
        return resolved == null ? this.name : resolved;
    }

    /** null 表示保留来源说明文字；解析结果为空列表时，明确清除当前查看者的说明文字。 */
    public List<String> localizedLore(String locale) {
        if (this.localizedLore.isEmpty()) return this.lore;
        return this.localizedLore.stream().map(line -> line.resolveLore(locale))
                .filter(line -> line != null && !line.isBlank()).toList();
    }

    public RecipeItem withName(String name) {
        return new RecipeItem(this.provider, this.id, this.icon, name, this.lore, this.localizedNames, this.localizedLore);
    }

    public RecipeItem withLore(List<String> lore) {
        return new RecipeItem(this.provider, this.id, this.icon, this.name, lore, this.localizedNames, this.localizedLore);
    }

    public static RecipeItem of(String id) {
        return of(id != null && id.startsWith("minecraft:") ? "minecraft" : "craftengine", id);
    }

    public static RecipeItem of(String provider, String id) {
        return new RecipeItem(provider, id, null, null, null);
    }

    public static RecipeItem stack(String provider, String id, ItemStack icon) {
        if (icon == null) throw new IllegalArgumentException("icon must not be null");
        return new RecipeItem(provider, id, icon, null, null);
    }
}
