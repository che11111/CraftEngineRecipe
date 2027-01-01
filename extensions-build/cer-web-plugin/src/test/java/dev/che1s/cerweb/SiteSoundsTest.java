package dev.che1s.cerweb;

import dev.che1s.craftenginerecipe.config.SoundSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class SiteSoundsTest {
    @TempDir Path root;

    @Test void readsMergedFabricProfileOnlyForTheRequestedRelease() throws Exception {
        Path profile = Files.createDirectories(root.resolve("versions/26.4.1-Fabric"));
        Files.writeString(profile.resolve("26.4.1-Fabric.json"), "{\"assetIndex\":{\"id\":\"36\"}}");
        String hash = "ab".repeat(20);
        Path indexes = Files.createDirectories(root.resolve("assets/indexes"));
        Files.writeString(indexes.resolve("36.json"),
                "{\"objects\":{\"minecraft/sounds.json\":{\"hash\":\"" + hash + "\"}}}");
        Path objects = Files.createDirectories(root.resolve("assets/objects/ab"));
        Files.writeString(objects.resolve(hash), "{}");
        try (var assets = new LauncherAssets(root, root.toString(), "26.4.1", false);
             var sounds = assets.open("minecraft/sounds.json")) {
            assertNotNull(sounds);
            assertEquals(2, sounds.readAllBytes().length);
        }
        try (var assets = new LauncherAssets(root, root.toString(), "26.4", false)) {
            assertNull(assets.open("minecraft/sounds.json"));
        }
    }

    @Test void appliesGameParametersAndPackPriorityWithoutNetwork() throws Exception {
        byte[] clip = {4, 2};
        var menu = new SoundSettings("UI_BUTTON_CLICK-1-2", "", "minecraft:ui.button.click-0.5-0.75",
                "", "example:missing", "", "", List.of(), List.of());
        var warnings = new HashSet<String>();
        try (var packs = new PackAssets()) {
            packs.add(Map.of("assets/minecraft/sounds.json",
                    "{\"ui.button.click\":{\"sounds\":[\"old\"]}}".getBytes()));
            packs.add(Map.of("assets/minecraft/sounds.json",
                    "{\"ui.button.click\":{\"replace\":true,\"sounds\":[{\"name\":\"example:next\",\"type\":\"event\"}]}}".getBytes(),
                    "assets/example/sounds.json", "{\"next\":{\"sounds\":[{\"name\":\"example:chosen\",\"weight\":3}]}}".getBytes(),
                    "assets/example/sounds/chosen.ogg", clip));
            var settings = new SiteSounds.Settings("26.3", root.toString(), false, menu);
            var actions = SiteSounds.write(root, root, packs, settings, warnings);
            assertEquals(Set.of("category", "click"), actions.keySet());
            assertEquals(Set.of("sound: example:missing"), warnings);
            var sound = actions.get("click").getFirst();
            assertEquals(.5f, sound.volume());
            assertEquals(.75f, sound.pitch());
            assertEquals(3, sound.weight());
            assertEquals(2f, actions.get("category").getFirst().pitch());
            assertEquals(sound.file(), actions.get("category").getFirst().file());
            assertArrayEquals(clip, Files.readAllBytes(root.resolve("assets/sounds").resolve(sound.file())));
        }
    }
}
