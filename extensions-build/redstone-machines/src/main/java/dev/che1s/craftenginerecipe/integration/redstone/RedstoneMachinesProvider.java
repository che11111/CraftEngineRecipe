package dev.che1s.craftenginerecipe.integration.redstone;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

public final class RedstoneMachinesProvider implements RecipeSourceProvider {
    static final String ID = "redstone_machines";

    @Override public String id() { return ID; }
    @Override public String displayName() { return "Redstone Machines"; }
    @Override public String defaultMode() { return "enabled"; }

    @Override
    public RecipeSource create(SourceContext context) {
        Path file = configuration(context.extensionDataFolder());
        return new RecipeSource() {
            @Override public String id() { return ID; }
            @Override public boolean ready() { return true; }

            @Override public long revision() {
                try {
                    return Files.getLastModifiedTime(file).toMillis();
                } catch (IOException error) {
                    throw new UncheckedIOException("Cannot access " + file, error);
                }
            }

            @Override public List<DisplayRecipe> capture() {
                var names = MachineNames.fromJar(context.extensionJar(), file.resolveSibling("lang"));
                return MachineDefinition.load(file, names).stream().map(machine ->
                        machine.recipe(machine.stationIcon())).toList();
            }
        };
    }

    static Path configuration(Path folder) {
        Path file = folder.resolve("config.yml");
        if (Files.exists(file)) return file;
        try {
            Files.createDirectories(folder);
            Path staging = Files.createTempFile(folder, ".machines-", ".tmp");
            try (var defaults = RedstoneMachinesProvider.class.getResourceAsStream("/defaults/machines.yml")) {
                if (defaults == null) throw new IOException("Missing bundled defaults/machines.yml");
                Files.copy(defaults, staging, StandardCopyOption.REPLACE_EXISTING);
                Files.move(staging, file);
            } catch (FileAlreadyExistsException alreadyInstalled) {
                // A second source initialization published the same default first.
            } finally {
                Files.deleteIfExists(staging);
            }
        } catch (IOException error) {
            throw new UncheckedIOException("Cannot install " + file, error);
        }
        return file;
    }
}
