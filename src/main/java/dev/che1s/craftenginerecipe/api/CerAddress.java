package dev.che1s.craftenginerecipe.api;

import java.util.Objects;

/** 配方、工作站和可复用布局的公开地址。 */
public record CerAddress(Kind kind, String source, String id) {
    public static final String WORLDGEN_STATION = "minecraft_worldgen:natural_generation";

    public enum Kind {
        RECIPE("cer-recipe:"),
        STATION("cer-station:"),
        LAYOUT("cer-layout:");

        private final String prefix;

        Kind(String prefix) {
            this.prefix = prefix;
        }
    }

    public CerAddress {
        Objects.requireNonNull(kind, "kind");
        source = RecipeValidation.provider(source);
        if (kind == Kind.STATION && source.equals("craftengine_worldgen")
                && WORLDGEN_STATION.equals(id)) {
            source = "minecraft_worldgen";
        }
        if (id == null || id.isBlank() || id.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("CER address id must be nonempty and contain no whitespace");
        }
    }

    public static CerAddress recipe(String extensionId, String recipeId) {
        return new CerAddress(Kind.RECIPE, extensionId, recipeId);
    }

    public static CerAddress station(String extensionId, String workstationId) {
        return new CerAddress(Kind.STATION, extensionId, workstationId);
    }

    /** 多个配方来源共用的内置工作站。其余工作站默认由提供该配方的扩展定义。 */
    public static String stationOwner(String recipeOwner, String stationId) {
        if (stationId.startsWith("kc:")) return "kaleidoscope";
        if (stationId.startsWith("farmersdelight:")) return "farmersdelight";
        if (WORLDGEN_STATION.equals(stationId) && recipeOwner.equals("craftengine_worldgen")) {
            return "minecraft_worldgen";
        }
        return switch (stationId) {
            case "minecraft:cultivation", "minecraft:tree_growth" -> "minecraft_cultivation";
            case "minecraft:crafting", "minecraft:smelting", "minecraft:blasting", "minecraft:smoking",
                    "minecraft:campfire", "minecraft:campfire_cooking", "minecraft:stonecutting",
                    "minecraft:smithing", "minecraft:brewing" -> "craftengine";
            default -> recipeOwner;
        };
    }

    public static CerAddress layout(String extensionId, String layoutId) {
        return new CerAddress(Kind.LAYOUT, extensionId, layoutId);
    }

    public static String localStationId(String id) {
        return id != null && id.startsWith(Kind.STATION.prefix) ? parse(id, Kind.STATION).id() : id;
    }

    public static CerAddress parse(String address, Kind kind) {
        Objects.requireNonNull(kind, "kind");
        if (address == null || !address.startsWith(kind.prefix)) {
            throw new IllegalArgumentException("Expected " + kind.prefix + "<source>/<id>");
        }
        int slash = address.indexOf('/', kind.prefix.length());
        if (slash <= kind.prefix.length() || slash == address.length() - 1) {
            throw new IllegalArgumentException("Expected " + kind.prefix + "<source>/<id>");
        }
        return new CerAddress(kind, address.substring(kind.prefix.length(), slash), address.substring(slash + 1));
    }

    /** 校验完整布局地址，手写布局可使用文档内的名称。 */
    public static String canonicalLayoutReference(String reference) {
        if (reference != null && reference.startsWith(Kind.LAYOUT.prefix)) {
            CerAddress address = parse(reference, Kind.LAYOUT);
            return address.toString();
        }
        return reference;
    }

    @Override
    public String toString() {
        return kind.prefix + source + "/" + id;
    }
}
