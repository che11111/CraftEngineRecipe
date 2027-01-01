package dev.che1s.craftenginerecipe.integration.extension;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExtensionManagerTest {
    @TempDir Path temporary;

    @Test
    void integrationDefaultsRetainYamlTypesAndComments() throws Exception {
        var descriptor = new YamlConfiguration();
        descriptor.loadFromString("""
                integration-defaults:
                  mode: ask
                  cultivation: false
                  export-missing: true
                  label: 'true'
                  gui:
                    # 界面主题
                    # Interface theme
                    theme: standard
                """);
        var defaults = ExtensionManager.loadIntegrationDefaults(descriptor);
        assertEquals(Map.of("cultivation", false, "export-missing", true, "label", "true", "gui.theme", "standard"), defaults.options());
        assertEquals(List.of("界面主题", "Interface theme"), defaults.comments().get("gui.theme"));
        assertFalse(defaults.option("cultivation", true));
        assertTrue(defaults.option("export-missing", false));
        assertEquals("standard", defaults.option("gui.theme", "legacy"));
        assertEquals("custom", defaults.option("gui.unknown", "custom"));
    }

    @Test
    void normalizesBukkitSnapshotSuffixesBeforeExtensionChecks() {
        assertEquals("1.21.1", ExtensionManager.normalizeMinecraftVersion("1.21.1-R0.1-SNAPSHOT"));
        assertEquals("1.21.11", ExtensionManager.normalizeMinecraftVersion(" 1.21.11 "));
        assertEquals("26.1.2", ExtensionManager.normalizeMinecraftVersion("26.1.2+build.74"));
        assertNull(ExtensionManager.normalizeMinecraftVersion("unknown"));
    }

    @Test
    void invalidPresentMetadataRejectsTheDefinitionInsteadOfLoadingAnEmptyFallback() throws Exception {
        Path jar = this.extensionJar("invalid.jar", "declared-id", "1.2.0");
        try (var loader = new java.net.URLClassLoader(new java.net.URL[]{jar.toUri().toURL()}, null)) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () ->
                    ExtensionManager.loadDefinition(loader, jar, "actual-provider-id",
                            java.util.logging.Logger.getAnonymousLogger()));
            assertTrue(error.getMessage().contains("does not match provider id"));
        }
    }

    @Test
    void dependencyVersionConstraintsSupportRangesAndSnapshots() {
        assertTrue(ExtensionManager.versionMatches("1.3.1-SNAPSHOT", ">=1.3.1"));
        assertTrue(ExtensionManager.versionMatches("26.9.2", ">=26.9.2 <27.0.0"));
        assertFalse(ExtensionManager.versionMatches("1.0.2", ">=1.0.3"));
        assertTrue(ExtensionManager.versionMatches("3.6.58", "=3.6.58"));
        assertTrue(ExtensionManager.versionMatches("1.2.0-alpha5", ">=1.2.0-alpha5"));
        assertTrue(ExtensionManager.versionMatches("1.2.0", ">=1.2.0-alpha5"));
        assertFalse(ExtensionManager.versionMatches("1.2.0-alpha4", ">=1.2.0-alpha5"));
        assertFalse(ExtensionManager.versionMatches("1.2.0-alpha.2", ">=1.2.0-alpha5"));
        assertTrue(ExtensionManager.versionMatches("1.2.0-alpha10", ">=1.2.0-alpha5"));
        assertTrue(ExtensionManager.versionMatches("1.2.0-alpha.10", "=1.2.0-alpha10"));
        assertFalse(ExtensionManager.versionMatches("1.2.0-alpha5", ">=1.2.0-alpha10"));
        assertTrue(ExtensionManager.versionMatches("1.2.0+build.4", "=1.2.0"));
        assertEquals(0, ExtensionManager.compareVersions("1.2.0.0", "1.2.0"));
        assertTrue(ExtensionManager.versionMatches("1.2.0.10", ">=1.2.0.2 <1.2.1.0"));
        assertFalse(ExtensionManager.versionMatches("1.2.0.0", ">=1.2.0.1"));
    }

    @Test
    void managedOwnershipMarkersUseStableUnversionedJarNames() {
        assertEquals("cer-ext-craftengine.jar",
                ExtensionManager.canonicalJarName("cer-ext-craftengine_v1.2.0.jar"));
        assertEquals("cer-ext-craftengine.jar",
                ExtensionManager.canonicalJarName("cer-ext-craftengine_v1.2.0.0.jar"));
        assertEquals("cer-ext-farmersdelight.jar",
                ExtensionManager.canonicalJarName("cer-ext-farmersdelight.jar"));
        assertEquals("cer-ext-trailandtalesdelight.jar",
                ExtensionManager.canonicalJarName("cer-ext-trailandtalesdelight_v26.3+build.4.jar"));
    }

    @Test
    void extensionFingerprintChangesWhenJarSetChanges() throws Exception {
        Path first = Files.writeString(this.temporary.resolve("one.jar"), "one");
        List<String> initial = ExtensionManager.fingerprint(List.of(first));

        Path second = Files.writeString(this.temporary.resolve("two.jar"), "two");
        List<String> added = ExtensionManager.fingerprint(List.of(first, second));
        assertNotEquals(initial, added);

        Files.delete(second);
        assertEquals(initial, ExtensionManager.fingerprint(List.of(first)));
    }

    @Test
    void sharedResourcePackIsAcceptedOnlyWhenBundledContentsMatch() throws Exception {
        Path first = resourcePackJar("worldgen-one.jar", "same texture");
        Path identical = resourcePackJar("worldgen-two.jar", "same texture");
        Path different = resourcePackJar("worldgen-three.jar", "different texture");

        assertTrue(ExtensionManager.sameResourcePackContents(
                first, identical, "cer_minecraft_worldgen_gui"));
        assertFalse(ExtensionManager.sameResourcePackContents(
                first, different, "cer_minecraft_worldgen_gui"));
    }

    @Test
    void worldgenExtensionsDeclareAndBundleTheSameResourcePack() throws Exception {
        String pack = "cer_minecraft_worldgen_gui";
        Path craftEngine = Path.of("extensions-build", "craftengine-worldgen",
                "src/main/resources/resourcepack", pack);
        Path minecraft = Path.of("extensions-build", "minecraft-worldgen",
                "src/main/resources/resourcepack", pack);
        for (String module : List.of("craftengine-worldgen", "minecraft-worldgen")) {
            YamlConfiguration extension = YamlConfiguration.loadConfiguration(Path.of(
                    "extensions-build", module, "src/main/resources/extension.yml").toFile());
            assertEquals(List.of(pack), extension.getStringList("resource-packs"), module);
        }
        assertEquals(resourceFiles(craftEngine), resourceFiles(minecraft));
    }

    private static Map<String, String> resourceFiles(Path directory) throws Exception {
        try (var paths = Files.walk(directory)) {
            return paths.filter(Files::isRegularFile).collect(java.util.stream.Collectors.toMap(
                    path -> directory.relativize(path).toString(), path -> {
                        try {
                            return java.util.Base64.getEncoder().encodeToString(Files.readAllBytes(path));
                        } catch (java.io.IOException error) {
                            throw new java.io.UncheckedIOException(error);
                        }
                    }));
        }
    }

    @Test
    void selectsHighestDeclaredExtensionVersionForCanonicalName() throws Exception {
        Path old = extensionJar("cer-ext-same_v1.0.0.jar", "same", "1.0.0");
        Path latest = extensionJar("cer-ext-same_v2.0.0.jar", "same", "2.0.0");

        assertEquals(List.of(latest), ExtensionManager.selectLatestByCanonicalName(
                List.of(latest, old)));
    }

    @Test
    void selectsIndependentExtensionRevisionsNumerically() throws Exception {
        Path initial = extensionJar("cer-ext-same_v1.2.0.0.jar", "same", "1.2.0.0");
        Path firstRevision = extensionJar("cer-ext-same_v1.2.0.1.jar", "same", "1.2.0.1");
        Path secondRevision = extensionJar("cer-ext-same_v1.2.0.2.jar", "same", "1.2.0.2");
        Path tenthRevision = extensionJar("cer-ext-same_v1.2.0.10.jar", "same", "1.2.0.10");
        Path otherExtension = extensionJar("cer-ext-other_v1.2.0.0.jar", "other", "1.2.0.0");

        assertEquals(List.of(firstRevision), ExtensionManager.selectLatestByCanonicalName(
                List.of(firstRevision, initial)));
        assertEquals(List.of(tenthRevision, otherExtension), ExtensionManager.selectLatestByCanonicalName(
                List.of(secondRevision, otherExtension, initial, tenthRevision, firstRevision)));
    }

    @Test
    void craftorithmPylonAndMekanizedRequireAdminConfirmationByDefault() {
        for (String id : List.of("craftorithm", "pylon", "mekanized")) {
            Path file = Path.of("extensions-build", id, "src/main/resources/extension.yml");
            var descriptor = YamlConfiguration.loadConfiguration(file.toFile());
            assertEquals("ask", ExtensionManager.loadIntegrationDefaults(descriptor).mode(), id);
        }
    }

    @Test
    void bundledExtensionsShipUniformDeclarations() throws Exception {
        Map<String, String> modules = Map.of(
                "craftengine", "craftengine",
                "craftengine_cultivation", "craftengine-cultivation",
                "minecraft_cultivation", "minecraft-cultivation",
                "farmersdelight", "farmersdelight",
                "farmersdelightpro", "farmersdelightpro",
                "trailandtalesdelight", "trailtalesdelight",
                "kaleidoscope", "kaleidoscope",
                "customcrops", "customcrops");
        DocumentBuilderFactory pomFactory = DocumentBuilderFactory.newInstance();
        pomFactory.setNamespaceAware(true);

        for (var entry : modules.entrySet()) {
            Path file = Path.of("extensions-build", entry.getValue(),
                    "src/main/resources/extension.yml");
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file.toFile());
            assertEquals(1, yaml.getInt("schema"), entry.getKey());
            assertEquals(entry.getKey(), yaml.getString("id"), entry.getKey());
            var pom = pomFactory.newDocumentBuilder().parse(
                    Path.of("extensions-build", entry.getValue(), "pom.xml").toFile());
            String moduleVersion = XPathFactory.newInstance().newXPath().evaluate(
                    "/*[local-name()='project']/*[local-name()='version']", pom).trim();
            assertFalse(moduleVersion.isBlank(), entry.getKey() + " must declare its own version");
            assertEquals(moduleVersion, yaml.getString("version"), entry.getKey());
            String requiredCore = switch (entry.getKey()) {
                case "minecraft_cultivation", "craftengine_cultivation" -> ">=1.2.0-alpha13";
                case "kaleidoscope" -> ">=1.2.0-alpha11";
                default -> ">=1.2.0-alpha5";
            };
            assertEquals(requiredCore, yaml.getString("requires-cer"), entry.getKey());
            for (String locale : dev.che1s.craftenginerecipe.i18n.LanguageManager.supportedLocales()) {
                assertFalse(yaml.getString("names." + locale, "").isBlank(),
                        entry.getKey() + " names." + locale);
                assertFalse(yaml.getString("descriptions." + locale, "").isBlank(),
                        entry.getKey() + " descriptions." + locale);
            }
            assertEquals("che1s", yaml.getString("author"), entry.getKey());
            assertEquals(dev.che1s.craftenginerecipe.i18n.LanguageManager.supportedLocales(),
                    yaml.getStringList("supported-languages"), entry.getKey());
            assertFalse(yaml.getStringList("integration-button.icons").isEmpty(), entry.getKey());
            String expectedMode = List.of("craftengine", "craftengine_cultivation",
                    "minecraft_cultivation").contains(entry.getKey())
                    ? "enabled" : "ask";
            assertEquals(expectedMode, yaml.getString("integration-defaults.mode"), entry.getKey());
            assertTrue(yaml.isBoolean("integration-defaults.cultivation"), entry.getKey());
            assertTrue(yaml.isBoolean("integration-defaults.export-missing"), entry.getKey());
            assertTrue(yaml.isBoolean("integration-defaults.reexport-on-reload"), entry.getKey());
            assertTrue(yaml.isBoolean(
                    "integration-defaults.reexport-craftengine-on-ce-reload"), entry.getKey());
            if (entry.getKey().equals("farmersdelight")) {
                var dependency = yaml.getMapList("dependencies.plugins").getFirst();
                assertEquals(List.of("FarmersDelight"),
                        dependency.get("actual-names"), entry.getKey());
            }
            if (entry.getKey().equals("farmersdelightpro")) {
                var dependency = yaml.getMapList("dependencies.plugins").getFirst();
                assertEquals("Farmersdelight-Plugin-Pro", dependency.get("name"), entry.getKey());
                assertEquals(List.of("Farmersdelight-Plugin-Pro"),
                        dependency.get("actual-names"), entry.getKey());
            }

            YamlConfiguration workstation = YamlConfiguration.loadConfiguration(
                    Path.of("extensions-build", entry.getValue(),
                            "src/main/resources/workstation-presets.yml").toFile());
            assertEquals(2, workstation.getInt("schema"), entry.getKey());
            assertFalse(workstation.getStringList("folder.icons").isEmpty(), entry.getKey());
            assertFalse(workstation.getStringList("folder.icons").contains("minecraft:bundle"), entry.getKey());
            assertFalse(workstation.getString("folder.id", "").isBlank(), entry.getKey());
            assertTrue(workstation.getBoolean("presentation.styles.en_US.remove-spaces"),
                    entry.getKey());
            assertFalse(workstation.getBoolean("presentation.styles.en_US.bold"), entry.getKey());
            assertTrue(workstation.getBoolean("presentation.styles.zh_CN.bold"), entry.getKey());
            YamlConfiguration categories = YamlConfiguration.loadConfiguration(
                    Path.of("extensions-build", entry.getValue(),
                            "src/main/resources/category-presets.yml").toFile());
            assertEquals(1, categories.getInt("schema"), entry.getKey());
            assertTrue(categories.isList("presets"), entry.getKey());
            for (var preset : categories.getMapList("presets")) {
                assertTrue(preset.get("icons") instanceof List<?> icons && !icons.isEmpty()
                        && icons.stream().anyMatch(icon -> icon.toString().startsWith("minecraft:"))
                        && !icons.contains("minecraft:bundle"), entry.getKey() + " " + preset.get("id"));
            }
        }

        YamlConfiguration farmersDelight = YamlConfiguration.loadConfiguration(Path.of(
                "extensions-build", "farmersdelight",
                "src/main/resources/extension.yml").toFile());
        assertEquals("farmersdelight", farmersDelight.getString("language-source"));
        assertEquals(List.of("cer_fd_gui"), farmersDelight.getStringList("resource-packs"));
        assertEquals(List.of("farmersdelight:cooking_pot", "minecraft:cauldron"),
                farmersDelight.getStringList("integration-button.icons"));
        assertTrue(farmersDelight.getMapList("dependencies.plugins").stream()
                .noneMatch(dependency -> dependency.containsKey("package-prefixes")));
        YamlConfiguration workstation = YamlConfiguration.loadConfiguration(Path.of(
                "extensions-build", "farmersdelight",
                "src/main/resources/workstation-presets.yml").toFile());
        assertEquals(List.of("farmersdelight:cooking_pot", "farmersdelight:cutting_board",
                        "farmersdelight:skillet", "farmersdelight:special"),
                workstation.getMapList("navigation").stream()
                        .map(entry -> String.valueOf(entry.get("id"))).toList());

        YamlConfiguration trailTales = YamlConfiguration.loadConfiguration(Path.of(
                "extensions-build", "trailtalesdelight",
                "src/main/resources/workstation-presets.yml").toFile());
        assertEquals(workstation.getString("folder.id"), trailTales.getString("folder.id"));
        for (String locale : dev.che1s.craftenginerecipe.i18n.LanguageManager.supportedLocales()) {
            assertFalse(workstation.getString("folder.name." + locale, "").isBlank(), locale);
            assertFalse(workstation.getStringList("folder.lore." + locale).isEmpty(), locale);
        }

        Path cultivationLang = Path.of("extensions-build", "minecraft-cultivation",
                "src/main/resources/lang");
        for (String locale : dev.che1s.craftenginerecipe.i18n.LanguageManager.supportedLocales()) {
            assertTrue(Files.isRegularFile(cultivationLang.resolve(locale + ".yml")), locale);
        }
    }

    private Path extensionJar(String fileName, String id, String version) throws Exception {
        Path jar = this.temporary.resolve(fileName);
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar))) {
            output.putNextEntry(new JarEntry("extension.yml"));
            output.write(("schema: 1\nid: " + id + "\nversion: \"" + version
                    + "\"\nrequires-cer: \">=1.2.0-alpha5\"\n")
                    .getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }
        return jar;
    }

    private Path resourcePackJar(String fileName, String texture) throws Exception {
        Path jar = this.temporary.resolve(fileName);
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar))) {
            output.putNextEntry(new JarEntry(
                    "resourcepack/cer_minecraft_worldgen_gui/pack.yml"));
            output.write("namespace: cer_minecraft_worldgen_gui\n"
                    .getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
            output.putNextEntry(new JarEntry(
                    "resourcepack/cer_minecraft_worldgen_gui/recipe_world.png"));
            output.write(texture.getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }
        return jar;
    }

    @Test
    void rejectsObsoleteWorkstationPresets() throws Exception {
        Path jar = this.temporary.resolve("obsolete-preset.jar");
        try (var output = new JarOutputStream(Files.newOutputStream(jar))) {
            output.putNextEntry(new JarEntry("workstation-presets.yml"));
            output.write("schema: 1\nfolder: old\n".getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }
        try (var loader = new java.net.URLClassLoader(new java.net.URL[]{jar.toUri().toURL()}, null)) {
            var error = assertThrows(IllegalArgumentException.class,
                    () -> ExtensionManager.loadWorkstationPresets(loader, jar));
            assertTrue(error.getMessage().contains("workstation-presets.yml schema 1"));
        }
    }

    @Test
    void loadsLocalizedWorkstationFolderPresentationFromSchemaTwo() throws Exception {
        Path jar = this.temporary.resolve("folder-preset.jar");
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar))) {
            output.putNextEntry(new JarEntry("workstation-presets.yml"));
            output.write("""
                    schema: 2
                    folder:
                      id: shared_food
                      icon: farmersdelight:cooking_pot
                      icons: [minecraft:cauldron]
                      name:
                        zh_CN: 农夫乐事
                        en_US: Farmer's Delight
                      lore:
                        zh_CN: [浏览工作站]
                        en_US: [Browse workstations]
                    navigation: []
                    """.getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }
        try (var loader = new java.net.URLClassLoader(new java.net.URL[]{jar.toUri().toURL()}, null)) {
            var preset = ExtensionManager.loadWorkstationPresets(loader, jar);
            assertEquals("shared_food", preset.folder());
            assertEquals(List.of("farmersdelight:cooking_pot", "minecraft:cauldron"), preset.folderIcons());
            assertEquals(Map.of("zh_CN", "农夫乐事", "en_US", "Farmer's Delight"),
                    preset.folderName().yamlValue());
            assertEquals(Map.of("zh_CN", List.of("浏览工作站"), "en_US", List.of("Browse workstations")),
                    preset.folderLore().yamlValue());
        }
    }

    @Test
    void everySharedWorkstationFolderHasLocalizedPresetPresentation() throws Exception {
        Map<String, List<YamlConfiguration>> folders = new java.util.LinkedHashMap<>();
        try (var modules = Files.list(Path.of("extensions-build"))) {
            for (Path module : modules.toList()) {
                Path file = module.resolve("src/main/resources/workstation-presets.yml");
                if (!Files.isRegularFile(file)) continue;
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file.toFile());
                folders.computeIfAbsent(yaml.getString("folder.id", ""), ignored -> new java.util.ArrayList<>())
                        .add(yaml);
            }
        }
        folders.remove("");
        for (var group : folders.entrySet()) {
            boolean hasLocalizedPresentation = group.getValue().stream().anyMatch(yaml ->
                    dev.che1s.craftenginerecipe.i18n.LanguageManager.supportedLocales().stream()
                            .allMatch(locale -> !yaml.getString("folder.name." + locale, "").isBlank()
                                    && !yaml.getStringList("folder.lore." + locale).isEmpty()));
            assertTrue(hasLocalizedPresentation, "folder.id=" + group.getKey());
        }
    }

    @Test
    void workstationPresentationDataControlsCompactionAndBold() {
        ExtensionManager.WorkstationPresentation presentation =
                new ExtensionManager.WorkstationPresentation(
                        List.of("farmersdelight:cooking_pot"),
                        List.of("farmersdelight:"),
                        java.util.Map.of(
                                "default", new ExtensionManager.WorkstationTitleStyle(false, false),
                                "en_us", new ExtensionManager.WorkstationTitleStyle(true, false),
                                "zh_cn", new ExtensionManager.WorkstationTitleStyle(false, true)));

        ExtensionManager.WorkstationTitleStyle english = presentation.style("en_US");
        ExtensionManager.WorkstationTitleStyle chinese = presentation.style("zh_CN");

        assertEquals("Farmer'sDelight·CookingPot",
                english.apply("Farmer's Delight · Cooking Pot"));
        assertFalse(english.bold());
        assertTrue(chinese.bold());
        assertEquals("农夫乐事·烹饪锅", chinese.apply("农夫乐事·烹饪锅"));
    }

    @Test
    void longestMatchingWorkstationPrefixOwnsDynamicEntries() {
        assertEquals("cer-ext-customcrops-pot.jar",
                ExtensionManager.longestMatchingPrefixOwner(
                        "customcrops:pot/default",
                        new java.util.LinkedHashMap<>(Map.of(
                                "cer-ext-customcrops.jar", List.of("customcrops:"),
                                "cer-ext-customcrops-pot.jar",
                                List.of("customcrops:pot/")))));
        assertEquals("", ExtensionManager.longestMatchingPrefixOwner(
                "local:station", Map.of("cer-ext-test.jar", List.of("test:"))));
    }

    @Test
    void extensionLanguageResourcesAreReadFromTheirOwnJar() throws Exception {
        Path jar = this.temporary.resolve("translation-extension.jar");
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar))) {
            output.putNextEntry(new JarEntry("lang/zh_CN.yml"));
            output.write("station: 原版·耕地\n".getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }

        try (var input = ExtensionManager.jarResource(jar, "lang/zh_CN.yml")) {
            assertEquals("station: 原版·耕地\n",
                    new String(input.readAllBytes(), StandardCharsets.UTF_8));
        }
    }
}
