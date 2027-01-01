package dev.che1s.craftenginerecipe.integration.trailtalesdelight;

import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrailTalesDelightExtensionTest {
    @Test
    void providerUsesDedicatedIdentityAndSourcePlugin() {
        TrailTalesDelightRecipeSourceProvider provider = new TrailTalesDelightRecipeSourceProvider();

        assertEquals("trailandtalesdelight", provider.id());
        assertEquals("TrailTalesDelight", provider.requiredPluginName());
        assertEquals("dev.che1s.trailtalesdelight.TrailTalesDelightPlugin",
                provider.requiredPluginMainClass());
        assertEquals("ask", provider.defaultMode());
    }

    @Test
    void allSupportedLanguagesProvideTheDedicatedStationTitle() throws Exception {
        for (String locale : LanguageManager.supportedLocales()) {
            String resource = "lang/" + locale + ".yml";
            try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertNotNull(input, resource);
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(input, StandardCharsets.UTF_8));
                String title = yaml.getString("station.title");
                assertNotNull(title, resource);
                switch (locale) {
                    case "zh_CN" -> assertEquals("樱途旅事·陶锅", title);
                    case "zh_TW" -> assertEquals("櫻途旅事·陶鍋", title);
                    default -> assertTrue(title.startsWith("Trail & Tales Delight·"), title);
                }
            }
        }
    }

    @Test
    void replacesTheDetailTitleAndPreservesTheNativeArtwork() {
        var background = Component.text("丞").font(net.kyori.adventure.key.Key.key("farmersdelight:custom"));
        var original = Component.empty().append(background)
                .append(Component.translatable("trailandtales_delight.recipe.detail_title"));
        var result = TrailTalesDelightRecipeSource.withStationTitle(original, "樱途旅事·陶锅");
        assertEquals(background, result.children().getFirst());
        assertEquals(Component.text("樱途旅事·陶锅"), result.children().getLast());
    }

    @Test
    void viewerInfoUsesThePlayerAwareDetailMethod() {
        RecordingView view = new RecordingView();
        Player player = (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(), new Class<?>[]{Player.class}, (proxy, method, args) -> null);

        List<Component> lines = TrailTalesDelightRecipeSource.detailInfoLines(view, player);

        assertEquals(List.of(Component.text("烹饪时间：2.0 秒")), lines);
        assertEquals(1, view.detailCalls);
        assertEquals(0, view.zeroArgumentCalls);
    }

    @Test
    void reflectionCanReadPrivateViewableRecipeImplementations() {
        assertEquals("ancient_coffee",
                TrailTalesDelightRecipeSource.call(new PrivateView(), "id"));
    }

    @Test
    void sourceRecipeIdsAreNamespacedCerIdentifiers() {
        assertEquals("trailandtalesdelight:trailandtales_delight/ancient_coffee",
                TrailTalesDelightRecipeSource.displayId("trailandtales_delight:ancient_coffee"));
    }

    @Test
    void nativeRecipeLayoutUsesSourceNavigationWithoutCerBackControl() {
        RecipeLayout layout = TrailTalesDelightRecipeSource.nativeUiLayout("title");

        assertTrue(layout.nativeUi());
        assertEquals(-1, layout.backSlot());
        assertEquals(-1, layout.previousSlot());
        assertEquals(-1, layout.nextSlot());
    }

    @Test
    void bundlesCategoryAndWorkstationNavigationPresets() throws Exception {
        try (InputStream categories = getClass().getClassLoader()
                .getResourceAsStream("category-presets.yml");
             InputStream workstations = getClass().getClassLoader()
                     .getResourceAsStream("workstation-presets.yml")) {
            assertNotNull(categories);
            assertNotNull(workstations);
            YamlConfiguration categoryYaml = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(categories, StandardCharsets.UTF_8));
            YamlConfiguration workstationYaml = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(workstations, StandardCharsets.UTF_8));

            assertEquals("trailandtales_delight",
                    categoryYaml.getMapList("presets").getFirst().get("id"));
            assertEquals("player",
                    categoryYaml.getMapList("presets").getFirst().get("visibility"));
            assertEquals("farmersdelight", categoryYaml.getMapList("presets").getFirst().get("folder"));
            assertEquals("farmersdelight", workstationYaml.getString("folder.id"));
            assertEquals("farmersdelight:cooking_pot", workstationYaml.getStringList("folder.icons").getFirst());
            assertEquals(List.of("trailandtalesdelight:"),
                    workstationYaml.getStringList("presentation.station-prefixes"));
            assertEquals("trailandtalesdelight:pottery_cooking_pot",
                    workstationYaml.getMapList("navigation").getFirst().get("id"));
        }
    }

    interface PublicView {
        String id();
    }

    private static final class PrivateView implements PublicView {
        @Override
        public String id() {
            return "ancient_coffee";
        }
    }

    static final class RecordingView {
        int detailCalls;
        int zeroArgumentCalls;

        public List<Component> detailInfoLines(Player player) {
            detailCalls++;
            return List.of(Component.text("烹饪时间：2.0 秒"));
        }

        public List<Component> detailInfoLines() {
            zeroArgumentCalls++;
            throw new AssertionError("player-less overload must not be selected");
        }
    }
}
