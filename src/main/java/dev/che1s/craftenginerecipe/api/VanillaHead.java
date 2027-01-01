package dev.che1s.craftenginerecipe.api;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

/** 使用 Minecraft 皮肤纹理识别原版头颅，无需在线查询。 */
public final class VanillaHead {
    public static final String PREFIX = "minecraft:player_head/texture/";

    private VanillaHead() {}

    public static ItemStack fromId(String id) {
        if (!id.startsWith(PREFIX)) return null;
        String hash = id.substring(PREFIX.length());
        if (!hash.matches("[a-f0-9]{32,64}")) return null;
        var skull = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) skull.getItemMeta();
        var profile = org.bukkit.Bukkit.createProfile(java.util.UUID.nameUUIDFromBytes(
                id.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        var textures = profile.getTextures();
        try {
            textures.setSkin(java.net.URI.create("https://textures.minecraft.net/texture/" + hash).toURL());
        } catch (java.net.MalformedURLException invalid) { throw new IllegalArgumentException(invalid); }
        profile.setTextures(textures);
        meta.setPlayerProfile(profile);
        skull.setItemMeta(meta);
        return skull;
    }

    public static String itemId(ItemStack stack) {
        if (stack == null || stack.getType() != Material.PLAYER_HEAD
                || !(stack.getItemMeta() instanceof SkullMeta meta)) return null;
        var profile = meta.getPlayerProfile();
        if (profile == null) return null;
        var skin = profile.getTextures().getSkin();
        if (skin == null || !"textures.minecraft.net".equalsIgnoreCase(skin.getHost())) return null;
        var path = skin.getPath();
        if (!path.matches("/texture/[0-9a-fA-F]{32,64}")) return null;
        return PREFIX + path.substring("/texture/".length()).toLowerCase(java.util.Locale.ROOT);
    }
}
