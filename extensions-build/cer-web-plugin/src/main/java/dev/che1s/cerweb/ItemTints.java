package dev.che1s.cerweb;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.awt.image.BufferedImage;
import java.io.IOException;

/** 所选物品模型声明的色表，方块面的 tintindex 和精灵图层编号共用同一套颜色索引。 */
record ItemTints(int[] colours) {
    static final int WHITE = 0xffffff;
    private static final ItemTints NONE = new ItemTints(new int[0]);

    static ItemTints resolve(JsonArray sources, PackAssets assets, Integer potionColour) throws IOException {
        if (sources == null || sources.isEmpty()) return NONE;
        int[] colours = new int[sources.size()];
        for (int i = 0; i < colours.length; i++) {
            var source = sources.get(i);
            colours[i] = source.isJsonObject() ? colour(source.getAsJsonObject(), assets, potionColour) : WHITE;
        }
        return new ItemTints(colours);
    }

    private static int colour(JsonObject source, PackAssets assets, Integer potionColour) throws IOException {
        return switch (PackAssets.string(source, "type", "")) {
            case "constant", "minecraft:constant" -> rgb(source.get("value"));
            case "potion", "minecraft:potion" -> potionColour == null ? rgb(source.get("default")) : potionColour;
            case "grass", "minecraft:grass" -> {
                var grass = assets.texture("minecraft:colormap/grass");
                if (grass == null) yield WHITE;
                // Minecraft 以温度和「降水量乘以温度」为坐标从草地色图取色。
                double temperature = climate(source, "temperature", 0.5f);
                double humidity = climate(source, "downfall", 1) * temperature;
                int x = (int) ((1 - temperature) * (grass.getWidth() - 1));
                int y = (int) ((1 - humidity) * (grass.getHeight() - 1));
                yield grass.getRGB(x, y) & WHITE;
            }
            default -> WHITE;
        };
    }

    private static float climate(JsonObject source, String key, float fallback) {
        var value = source.get(key);
        return numeric(value) ? Math.clamp(value.getAsFloat(), 0, 1) : fallback;
    }

    private static boolean numeric(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber();
    }

    private static int rgb(JsonElement value) {
        if (numeric(value)) return value.getAsInt() & WHITE;
        if (value == null || !value.isJsonArray() || value.getAsJsonArray().size() != 3) return WHITE;
        int colour = 0;
        for (var channel : value.getAsJsonArray()) {
            if (!numeric(channel)) return WHITE;
            colour = (colour << 8) | (int) (Math.clamp(channel.getAsFloat(), 0, 1) * 255);
        }
        return colour;
    }

    int at(int index) {
        return index >= 0 && index < colours.length ? colours[index] : WHITE;
    }

    BufferedImage apply(BufferedImage source, int index) {
        int colour = at(index);
        if (colour == WHITE) return source;
        int w = source.getWidth(), h = source.getHeight();
        var pixels = source.getRGB(0, 0, w, h, null, 0, w);
        for (int i = 0; i < pixels.length; i++) pixels[i] = multiply(pixels[i], colour);
        var result = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        result.setRGB(0, 0, w, h, pixels, 0, w);
        return result;
    }

    static int multiply(int argb, int colour) {
        if (colour == WHITE) return argb;
        int r = ((argb >> 16) & 255) * ((colour >> 16) & 255) / 255;
        int g = ((argb >> 8) & 255) * ((colour >> 8) & 255) / 255;
        int b = (argb & 255) * (colour & 255) / 255;
        return (argb & 0xff000000) | (r << 16) | (g << 8) | b;
    }
}
