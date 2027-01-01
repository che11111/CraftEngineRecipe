package dev.che1s.craftenginerecipe.integration.mekanized;

import dev.che1s.craftenginerecipe.util.ResourcePackTranslations;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MekanizedBucketTranslationsTest {
    @Test
    void generatedPackSuppliesNamesForAllChineseFluidBuckets(@TempDir Path directory) throws IOException {
        var pack = directory.resolve("resource_pack.zip");
        var locales = List.of("zh_cn", "zh_tw");
        try (var output = new ZipOutputStream(Files.newOutputStream(pack))) {
            for (String locale : locales) {
                String path = "assets/cer_mekanized/lang/" + locale + ".json";
                try (var input = getClass().getResourceAsStream("/resourcepack/cer_mekanized/resourcepack/" + path)) {
                    assertNotNull(input);
                    output.putNextEntry(new ZipEntry(path));
                    input.transferTo(output);
                    output.closeEntry();
                }
            }
        }

        var fluids = Set.of("bioethanol", "brine", "chlorine", "deuterium", "ethene", "fusion_fuel",
                "heavy_water", "hydrofluoric_acid", "hydrogen", "hydrogen_chloride", "lithium",
                "nutritional_paste", "oxygen", "sodium", "steam", "sulfur_dioxide", "sulfur_trioxide",
                "sulfuric_acid", "superheated_sodium", "tritium", "uranium_hexafluoride", "uranium_oxide");
        for (String locale : locales) {
            var translations = ResourcePackTranslations.read(pack, List.of(locale)).translations();
            assertEquals(fluids.size(), translations.size());
            for (String fluid : fluids) {
                String key = "item.mekanized." + fluid + "_bucket";
                String name = translations.get(key);
                assertNotNull(name, key);
                assertTrue(name.length() > 1 && name.endsWith("桶"), key);
            }
            assertEquals("生物乙醇桶", translations.get("item.mekanized.bioethanol_bucket"));
            assertEquals(locale.equals("zh_cn") ? "液态氢桶" : "液態氫桶",
                    translations.get("item.mekanized.hydrogen_bucket"));
        }
    }
}
