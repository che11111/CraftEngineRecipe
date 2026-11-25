package dev.che1s.craftenginerecipe.platform.internal;

import dev.che1s.craftenginerecipe.platform.ModelResources;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.util.function.Consumer;

/** 从即将发布的 CE 配置捕获旧版模型路径与物品身份的对应关系。 */
final class LegacyItemModelResources implements ModelResources {
    static final String PACK_DIRECTORY = "cer_legacy_models";
    private final Consumer<Map<String, String>> publisher;

    LegacyItemModelResources(Consumer<Map<String, String>> publisher) {
        this.publisher = publisher;
    }

    @Override
    public List<String> requiredCorePacks(List<String> base) {
        List<String> packs = new ArrayList<>(base);
        if (!packs.contains(PACK_DIRECTORY)) packs.add(PACK_DIRECTORY);
        return List.copyOf(packs);
    }

    @Override
    public Prepared prepare(Path stagedSubpacks) throws IOException {
        return new Prepared(aliases(stagedSubpacks));
    }

    @Override
    public void publish(Prepared prepared) {
        this.publisher.accept(prepared.aliases());
    }

    static Map<String, String> aliases(Path subpacks) throws IOException {
        if (!Files.isDirectory(subpacks, LinkOption.NOFOLLOW_LINKS)) return Map.of();
        Map<String, String> result = new LinkedHashMap<>();
        try (var paths = Files.walk(subpacks)) {
            for (Path file : paths.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .filter(LegacyItemModelResources::configurationFile).sorted().toList()) {
                LoaderOptions options = new LoaderOptions();
                options.setAllowDuplicateKeys(false);
                try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    Object root = new Yaml(new SafeConstructor(options)).load(reader);
                    if (!(root instanceof Map<?, ?> document) || !(document.get("items") instanceof Map<?, ?> items)) continue;
                    for (var item : items.entrySet()) {
                        if (!(item.getKey() instanceof String id) || !(item.getValue() instanceof Map<?, ?> definition)) continue;
                        result.putIfAbsent(id, id);
                        if (definition.get("model") instanceof Map<?, ?> model
                                && model.get("path") instanceof String path) result.putIfAbsent(path, id);
                    }
                } catch (RuntimeException error) {
                    throw new IOException("Cannot read legacy item models from " + file, error);
                }
            }
        }
        result.put("minecraft:air", DefaultItemModelSupport.BLANK_ITEM);
        return Map.copyOf(result);
    }

    private static boolean configurationFile(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".yml") && !name.endsWith(".yaml")) return false;
        for (Path part : file) if (part.toString().equals("configuration")) return true;
        return false;
    }
}
