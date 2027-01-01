package dev.che1s.cerweb;

import io.papermc.paper.inventory.tooltip.TooltipContext;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.List;

/** 直接读取游戏生成的效果提示，保留滞留药水的时长倍率和复合药水的每项效果。 */
record PotionAppearance(Integer colour, List<Component> effects) {
    private static final PotionAppearance NONE = new PotionAppearance(null, List.of());

    static PotionAppearance read(ItemStack stack, ItemMeta meta) {
        if (!(meta instanceof PotionMeta potion)) return NONE;
        var lines = stack.computeTooltipLines(TooltipContext.create(), null);
        var effects = lines.stream().skip(1).filter(PotionAppearance::isEffect).toList();
        return new PotionAppearance(colour(potion), effects);
    }

    static boolean isEffect(Component line) {
        if (!(line instanceof TranslatableComponent translated)) return false;
        String key = translated.key();
        return key.startsWith("effect.") || key.equals("potion.withDuration") || key.equals("potion.withAmplifier");
    }

    private static Integer colour(PotionMeta potion) {
        if (potion.hasColor()) return potion.getColor().asRGB();
        var effects = new ArrayList<PotionEffect>();
        if (potion.hasBasePotionType()) effects.addAll(potion.getBasePotionType().getPotionEffects());
        effects.addAll(potion.getCustomEffects());
        // 按效果等级加权混色。没有可见粒子时采用资源包色源指定的默认值。
        int red = 0, green = 0, blue = 0, total = 0;
        for (var effect : effects) {
            if (!effect.hasParticles()) continue;
            var rgb = effect.getType().getColor();
            int weight = effect.getAmplifier() + 1;
            red += rgb.getRed() * weight;
            green += rgb.getGreen() * weight;
            blue += rgb.getBlue() * weight;
            total += weight;
        }
        return total == 0 ? null : (red / total << 16) | (green / total << 8) | (blue / total);
    }
}
