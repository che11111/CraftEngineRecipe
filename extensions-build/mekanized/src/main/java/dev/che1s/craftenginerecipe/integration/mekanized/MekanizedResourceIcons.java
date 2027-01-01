package dev.che1s.craftenginerecipe.integration.mekanized;

import org.bukkit.NamespacedKey;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

final class MekanizedResourceIcons {
    static final Map<String, NamespacedKey> MODELS = load();

    private MekanizedResourceIcons() {}

    private static Map<String, NamespacedKey> load() {
        var stream = Objects.requireNonNull(MekanizedResourceIcons.class.getResourceAsStream("/mekanized-resource-icons.txt"));
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            Map<String, NamespacedKey> models = new HashMap<>();
            for (String path; (path = reader.readLine()) != null; ) {
                models.put(path, new NamespacedKey("cer_mekanized", path));
            }
            return Map.copyOf(models);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
