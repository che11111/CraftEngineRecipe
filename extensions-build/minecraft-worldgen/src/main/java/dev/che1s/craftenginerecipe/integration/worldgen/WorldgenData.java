package dev.che1s.craftenginerecipe.integration.worldgen;

import java.util.List;
import java.util.Map;

/** 当前已加载的 CraftEngine 资源包中的自然生成条目。 */
public record WorldgenData(List<Feature> features, Map<String, Map<String, Object>> blocks,
                           Map<String, String> blockItems) {
    public record Feature(String id, String blockId, String type, List<String> worlds,
                          List<String> dimensions, List<String> biomes, String height,
                          Integer attempts, Integer rarity, Integer veinSize, List<String> substrates) { }
}
