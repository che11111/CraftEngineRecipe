package dev.che1s.cerweb;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/** 为使用实体渲染器的 Minecraft 物品定义提供静态物品栏模型。 */
final class SpecialItemModels {
    static JsonObject resolve(JsonObject base, JsonObject special, String profileTexture,
            List<Catalog.BannerLayer> bannerPatterns, PackAssets assets) throws IOException {
        String type = PackAssets.string(special, "type", "").replace("minecraft:", "");
        if (type.equals("head") || type.equals("player_head")) {
            return head(base, special, type.equals("player_head") ? "player" : PackAssets.string(special, "kind", ""), profileTexture);
        }
        if (type.equals("banner")) return banner(base, special, bannerPatterns, assets);
        if (type.equals("decorated_pot")) return decoratedPot(base);
        boolean chest = type.equals("chest");
        if (!chest && !type.equals("shulker_box")) return base;
        String skin = PackAssets.string(special, "texture", chest ? "minecraft:normal" : "minecraft:shulker");
        int split = skin.indexOf(':');
        String ns = split < 0 ? "minecraft" : skin.substring(0, split);
        String name = skin.substring(split + 1);
        var textures = new JsonObject();
        textures.addProperty("entity", ns + ":entity/" + (chest ? "chest/" : "shulker/") + name);
        var boxes = new JsonArray();
        if (chest) {
            box(boxes, 1, 0, 1, 14, 10, 14, 0, 19, true);
            box(boxes, 1, 9, 1, 14, 5, 14, 0, 0, true);
            box(boxes, 7, 7, 15, 2, 4, 1, 0, 0, true);
        } else {
            box(boxes, 0.01, 0, 0.01, 16, 8, 16, 0, 28, false);
            box(boxes, 0, 4, 0, 16, 12, 16, 0, 0, false);
        }
        var model = base.deepCopy();
        model.add("elements", boxes);
        model.add("textures", textures);
        return model;
    }

    private static JsonObject decoratedPot(JsonObject base) {
        var textures = new JsonObject();
        textures.addProperty("entity", "minecraft:entity/decorated_pot/decorated_pot_base");
        textures.addProperty("side", "minecraft:entity/decorated_pot/decorated_pot_side");
        var elements = new JsonArray();
        // Vanilla's DecoratedPotRenderer uses a 14×16 body and two deformed neck cubes.
        var body = box(elements, 1, 0, 1, 14, 16, 14, 0, 0, false, 32, 32);
        var faces = body.getAsJsonObject("faces");
        for (String side : List.of("north", "south", "west", "east")) {
            face(faces, side, 1, 0, 15, 16, 16, 16);
            faces.getAsJsonObject(side).addProperty("texture", "#side");
        }
        face(faces, "up", 0, 13, 14, 27, 32, 32);
        face(faces, "down", 14, 13, 28, 27, 32, 32);
        var rim = box(elements, 4, 17, 4, 8, 3, 8, 0, 0, true, 32, 32);
        rim.add("from", vector(4.1, 17.1, 4.1));
        rim.add("to", vector(11.9, 19.9, 11.9));
        var neck = box(elements, 5, 16, 5, 6, 1, 6, 0, 5, true, 32, 32);
        neck.add("from", vector(4.8, 15.8, 4.8));
        neck.add("to", vector(11.2, 17.2, 11.2));
        var model = base.deepCopy();
        model.add("textures", textures);
        model.add("elements", elements);
        return model;
    }

    private static JsonObject banner(JsonObject base, JsonObject special,
            List<Catalog.BannerLayer> patterns, PackAssets assets) throws IOException {
        BufferedImage texture = assets.texture("minecraft:entity/banner/banner_base");
        BufferedImage basePattern = assets.texture("minecraft:entity/banner/base");
        if (texture == null || basePattern == null) return null;

        texture = copy(texture);
        overlay(texture, tinted(basePattern, colour(PackAssets.string(special, "color", "white"))));
        for (var pattern : patterns.stream().limit(16).toList()) {
            BufferedImage layer = assets.texture(pattern.texture());
            if (layer != null) overlay(texture, tinted(layer, pattern.colour()));
        }

        var textures = new JsonObject();
        textures.addProperty("entity", assets.generatedTexture(texture));
        var elements = new JsonArray();
        // The item renderer shows the same standing-banner parts at inventory scale.
        bannerBox(elements, 1.3, 0.65, 8.67, 13.4, 26.7, 0.66, 0, 0, 20, 40, 1);
        bannerBox(elements, 7.33, -1.95, 7.33, 1.34, 28, 1.34, 44, 0, 2, 42, 2);
        bannerBox(elements, 1.3, 26.05, 7.33, 13.4, 1.34, 1.34, 0, 42, 20, 2, 2);

        var model = base.deepCopy();
        model.add("textures", textures);
        model.add("elements", elements);
        return model;
    }

    private static BufferedImage copy(BufferedImage source) {
        var result = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        var graphics = result.createGraphics();
        graphics.drawImage(source, 0, 0, null);
        graphics.dispose();
        return result;
    }

    private static BufferedImage tinted(BufferedImage source, int colour) {
        var result = copy(source);
        for (int y = 0; y < result.getHeight(); y++) {
            for (int x = 0; x < result.getWidth(); x++) {
                result.setRGB(x, y, ItemTints.multiply(result.getRGB(x, y), colour));
            }
        }
        return result;
    }

    private static int colour(String name) {
        try {
            return org.bukkit.DyeColor.valueOf(name.toUpperCase(Locale.ROOT)).getColor().asRGB();
        } catch (IllegalArgumentException exception) {
            return ItemTints.WHITE;
        }
    }

    private static void overlay(BufferedImage destination, BufferedImage layer) {
        if (destination.getWidth() != layer.getWidth() || destination.getHeight() != layer.getHeight()) return;
        for (int y = 0; y < destination.getHeight(); y++) {
            for (int x = 0; x < destination.getWidth(); x++) {
                int source = layer.getRGB(x, y);
                int sourceAlpha = source >>> 24;
                if (sourceAlpha == 0) continue;
                int target = destination.getRGB(x, y);
                int targetAlpha = target >>> 24;
                int outAlpha = sourceAlpha + targetAlpha * (255 - sourceAlpha) / 255;
                int red = channel(source, target, 16, sourceAlpha, targetAlpha, outAlpha);
                int green = channel(source, target, 8, sourceAlpha, targetAlpha, outAlpha);
                int blue = channel(source, target, 0, sourceAlpha, targetAlpha, outAlpha);
                destination.setRGB(x, y, (outAlpha << 24) | (red << 16) | (green << 8) | blue);
            }
        }
    }

    private static int channel(int source, int target, int shift,
            int sourceAlpha, int targetAlpha, int outputAlpha) {
        int sourceChannel = (source >> shift) & 255;
        int targetChannel = (target >> shift) & 255;
        int premultiplied = sourceChannel * sourceAlpha
                + targetChannel * targetAlpha * (255 - sourceAlpha) / 255;
        return Math.clamp(premultiplied / outputAlpha, 0, 255);
    }

    private static JsonObject bannerBox(JsonArray boxes, double x, double y, double z,
            double width, double height, double depth, int u, int v,
            int uvWidth, int uvHeight, int uvDepth) {
        var box = new JsonObject();
        box.add("from", vector(x, y, z));
        box.add("to", vector(x + width, y + height, z + depth));
        var faces = new JsonObject();
        face(faces, "west", u, v + uvDepth, u + uvDepth, v + uvDepth + uvHeight, 64, 64);
        // The special model flips Z, bringing the original north face toward the GUI.
        face(faces, "south", u + uvDepth, v + uvDepth,
                u + uvDepth + uvWidth, v + uvDepth + uvHeight, 64, 64);
        face(faces, "east", u + uvDepth + uvWidth, v + uvDepth,
                u + 2 * uvDepth + uvWidth, v + uvDepth + uvHeight, 64, 64);
        face(faces, "north", u + 2 * uvDepth + uvWidth, v + uvDepth,
                u + 2 * uvDepth + 2 * uvWidth, v + uvDepth + uvHeight, 64, 64);
        face(faces, "up", u + uvDepth, v, u + uvDepth + uvWidth, v + uvDepth, 64, 64);
        face(faces, "down", u + uvDepth, v + uvDepth + uvHeight,
                u + uvDepth + uvWidth, v + 2 * uvDepth + uvHeight, 64, 64);
        box.add("faces", faces);
        boxes.add(box);
        return box;
    }

    private static JsonObject head(JsonObject base, JsonObject special, String kind, String profileTexture) {
        String standard = switch (kind) {
            case "player" -> profileTexture == null ? "minecraft:entity/player/wide/steve" : profileTexture;
            case "zombie" -> "minecraft:entity/zombie/zombie";
            case "skeleton" -> "minecraft:entity/skeleton/skeleton";
            case "wither_skeleton" -> "minecraft:entity/skeleton/wither_skeleton";
            case "creeper" -> "minecraft:entity/creeper/creeper";
            case "piglin" -> "minecraft:entity/piglin/piglin";
            case "dragon" -> "minecraft:entity/enderdragon/dragon";
            default -> null;
        };
        if (standard == null) return null;
        var textures = new JsonObject();
        textures.addProperty("entity", PackAssets.string(special, "texture", standard)
                .replace("textures/", "").replace(".png", ""));
        var boxes = new JsonArray();
        switch (kind) {
            case "piglin" -> {
                box(boxes, 3, 0, 4, 10, 8, 8, 0, 0, false);
                box(boxes, 6, 0, 12, 4, 4, 1, 31, 1, false);
                box(boxes, 10, 0, 12, 1, 2, 1, 2, 4, false);
                box(boxes, 5, 0, 12, 1, 2, 1, 2, 0, false);
                var left = box(boxes, 12.5, 1, 6, 1, 5, 4, 51, 6, false);
                var right = box(boxes, 2.5, 1, 6, 1, 5, 4, 39, 6, false);
                rotate(left, 12.5, 6, 8, "z", 40);
                rotate(right, 3.5, 6, 8, "z", -40);
            }
            case "dragon" -> {
                dragonBox(boxes, -8, -8, -10, 16, 16, 16, 112, 30);
                dragonBox(boxes, -6, -1, -24, 12, 5, 16, 176, 44);
                dragonBox(boxes, -6, 4, -24, 12, 4, 16, 176, 65);
                for (int x : new int[]{-5, 3}) {
                    dragonBox(boxes, x, -12, -4, 2, 4, 6, 0, 0);
                    dragonBox(boxes, x, -3, -22, 2, 2, 4, 112, 0);
                }
            }
            default -> {
                boolean humanoid = kind.equals("zombie") || kind.equals("player");
                box(boxes, 4, 0, 4, 8, 8, 8, 0, 0, false, 64, humanoid ? 64 : 32);
                if (humanoid) {
                    var hat = box(boxes, 4, 0, 4, 8, 8, 8, 32, 0, false);
                    hat.add("from", vector(3.75, -.25, 3.75));
                    hat.add("to", vector(12.25, 8.25, 12.25));
                }
            }
        }
        var model = base.deepCopy();
        model.add("textures", textures);
        model.add("elements", boxes);
        return model;
    }

    private static void rotate(JsonObject box, double x, double y, double z, String axis, int angle) {
        var rotation = new JsonObject();
        rotation.add("origin", vector(x, y, z));
        rotation.addProperty("axis", axis);
        rotation.addProperty("angle", angle);
        box.add("rotation", rotation);
    }

    private static void dragonBox(JsonArray boxes, int x, int y, int z, int width, int height,
                                  int depth, int u, int v) {
        var box = box(boxes, 0, 0, 0, width, height, depth, u, v, false, 256, 256);
        double x0 = 8 + .75 * x, y0 = 8 - .75 * (y + height), z0 = 8 - .75 * (z + depth);
        box.add("from", vector(x0, y0, z0));
        box.add("to", vector(x0 + .75 * width, y0 + .75 * height, z0 + .75 * depth));
    }

    private static JsonObject box(JsonArray boxes, double x, double y, double z,
                            int width, int height, int depth, int u, int v, boolean bottomUp) {
        return box(boxes, x, y, z, width, height, depth, u, v, bottomUp, 64, 64);
    }

    private static JsonObject box(JsonArray boxes, double x, double y, double z,
                            int width, int height, int depth, int u, int v, boolean bottomUp,
                            int atlasWidth, int atlasHeight) {
        var box = new JsonObject();
        box.add("from", vector(x, y, z));
        box.add("to", vector(x + width, y + height, z + depth));
        var faces = new JsonObject();
        int sideTop = v + depth, sideBottom = sideTop + height;
        int y0 = bottomUp ? sideBottom : sideTop, y1 = bottomUp ? sideTop : sideBottom;
        face(faces, "west", u, y0, u + depth, y1, atlasWidth, atlasHeight);
        face(faces, "south", u + depth, y0, u + depth + width, y1, atlasWidth, atlasHeight);
        face(faces, "east", u + depth + width, y0, u + 2 * depth + width, y1, atlasWidth, atlasHeight);
        face(faces, "north", u + 2 * depth + width, y0, u + 2 * depth + 2 * width, y1, atlasWidth, atlasHeight);
        int top = bottomUp ? u + depth + width : u + depth;
        face(faces, "up", top, v, top + width, v + depth, atlasWidth, atlasHeight);
        face(faces, "down", bottomUp ? u + depth : top + width, v + depth,
                bottomUp ? u + depth + width : top + 2 * width, v, atlasWidth, atlasHeight);
        box.add("faces", faces);
        boxes.add(box);
        return box;
    }

    private static void face(JsonObject faces, String side, int x0, int y0, int x1, int y1, int atlasWidth, int atlasHeight) {
        var face = new JsonObject();
        face.addProperty("texture", "#entity");
        face.add("uv", vector(x0 * 16d / atlasWidth, y0 * 16d / atlasHeight,
                x1 * 16d / atlasWidth, y1 * 16d / atlasHeight));
        faces.add(side, face);
    }

    private static JsonArray vector(double... values) {
        var result = new JsonArray();
        for (double value : values) result.add(value);
        return result;
    }
}
