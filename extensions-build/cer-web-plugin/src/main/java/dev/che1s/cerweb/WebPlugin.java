package dev.che1s.cerweb;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import dev.che1s.craftenginerecipe.config.YamlDefaultsUpdater;
import dev.che1s.craftenginerecipe.recipe.PublicRecipeCatalog;
import dev.che1s.craftenginerecipe.recipe.RecipeIndex;

import net.momirealms.craftengine.core.plugin.CraftEngine;

import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import dev.che1s.craftenginerecipe.api.event.CerReloadCompleteEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.logging.Level;

public final class WebPlugin extends JavaPlugin implements Listener {
    private CraftEngineRecipePlugin core;
    private Path base;
    private YamlConfiguration settings;
    private final WebExportRequests requests = new WebExportRequests();
    private FtpDeploymentQueue ftpDeployments;
    private WebProgress settingsProgress = WebProgress.NONE;
    private WebProgress exportProgress = WebProgress.NONE;
    private WebProgress ftpProgress = WebProgress.NONE;
    private PublishedSite publication;
    private SiteHttpServer http;
    private final ExecutorService io =
            Executors.newSingleThreadExecutor(
                    r -> {
                        Thread t = new Thread(r, "CER static web export");
                        t.setDaemon(true);
                        return t;
                    });

    @Override
    public void onEnable() {
        ftpDeployments = new FtpDeploymentQueue(getLogger());
        core = CraftEngineRecipePlugin.get();
        try {
            base = WebDataDirectory.open(core.getDataFolder().toPath().resolve("extdata"));
        } catch (java.io.IOException ex) {
            getLogger().log(Level.SEVERE, "Could not prepare the CERWeb data directory", ex);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        try {
            Path config = base.resolve("config.yml");
            if (Files.notExists(config))
                try (var in = Objects.requireNonNull(getResource("config.yml"))) {
                    Files.copy(in, config);
                }
            settings = new YamlConfiguration();
            settings.load(config.toFile());
            publication = new PublishedSite(base);
            http = new SiteHttpServer(publication, getLogger());
            try {
                YamlDefaultsUpdater.update(config, getResource("config.yml"));
            } catch (java.io.IOException | org.bukkit.configuration.InvalidConfigurationException ex) {
                getLogger().warning("Using built-in defaults for missing config.yml entries (" + ex.getClass().getSimpleName() + ")");
            }
        } catch (Exception ex) {
            getLogger().severe("Could not load CER Web settings at " + base.resolve("config.yml") + " (" + ex.getClass().getSimpleName() + ")");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        try {
            SiteLanguages.install(base.resolve("lang"), LanguageManager.supportedLocales());
        } catch (java.io.IOException ex) {
            getLogger().log(Level.SEVERE, "Could not install CER Web interface languages", ex);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        http.configure(settings);
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getGlobalRegionScheduler()
                .runAtFixedRate(
                        this,
                        task -> exportIfReady(),
                        20,
                        100);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCoreReload(CerReloadCompleteEvent event) {
        readSettings(null);
    }

    private void exportIfReady() {
        if (!core.isReloadInProgress() && core.data().isReady()
                && core.externalRecipes().sourcesSettled()
                && !core.externalRecipes().loadInProgress()) {
            var version = core.recipeIndex().catalogVersion();
            if (requests.begin(version, settings.getBoolean("auto-export", true))) start(version);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1 || !args[0].equalsIgnoreCase("export")) return false;
        Bukkit.getGlobalRegionScheduler().execute(this, () -> readSettings(sender));
        sender.sendMessage("CER Web · Export requested · " + base.resolve("site"));
        return true;
    }

    private void readSettings(CommandSender sender) {
        long request = requests.readSettings(sender != null);
        var progress = WebProgress.begin(core, "web-reload", "read");
        settingsProgress = progress;
        Path file = base.resolve("config.yml");
        Bukkit.getAsyncScheduler().runNow(this, task -> {
            var fresh = new YamlConfiguration();
            try {
                fresh.load(file.toFile());
            } catch (Exception ex) {
                String message = "CER Web · Could not read " + file + " (" + ex.getClass().getSimpleName() + ")";
                getLogger().warning(message);
                if (!isEnabled()) return;
                Bukkit.getGlobalRegionScheduler().execute(this, () -> {
                    requests.finishSettings(request, false, false);
                    progress.finish(false);
                    if (sender instanceof Player player) {
                        player.getScheduler().run(this, ignored -> player.sendMessage(message), null);
                    } else if (sender != null) sender.sendMessage(message);
                });
                return;
            }
            if (isEnabled()) Bukkit.getGlobalRegionScheduler().execute(this, () -> {
                boolean apply = requests.finishSettings(request, true, fresh.getBoolean("reload-on-cer-reload", true));
                if (!apply) {
                    progress.finish(true);
                    return;
                }
                settings = fresh;
                progress.finish(http.configure(fresh));
                exportIfReady();
            });
        });
    }

    private void start(RecipeIndex.CatalogVersion generation) {
        var progress = WebProgress.begin(core, "web-export", "prepare");
        exportProgress = progress;
        try {
            var configured = settings;
            var catalog = new Catalog(core);
            var menuSounds = core.config().sounds();
            var packs = new LinkedHashSet<Path>();
            for (var pack : CraftEngine.instance().packManager().loadedPacks()) {
                if (pack.enabled())
                    for (var path : pack.resourcePackFolders())
                        if (Files.isDirectory(path.resolve("assets"))) packs.add(path);
            }
            // CE 从服务端 plugins 目录解析待合并的资源。先读取相同的原始目录和 ZIP，
            // 再应用为网页单独指定的覆盖配置。
            Path plugins = core.getDataFolder().toPath().getParent();
            var ceConfig =
                    YamlConfiguration.loadConfiguration(
                            plugins.resolve("CraftEngine/config.yml").toFile());
            for (String key : List.of("merge-external-folders", "merge-external-zip-files")) {
                for (String path : ceConfig.getStringList("resource-pack." + key)) {
                    Path source = plugins.resolve(path);
                    if (Files.exists(source)) packs.add(source);
                }
            }
            for (String path : configured.getStringList("resource-packs"))
                packs.add(WebDataDirectory.resolveAsset(base, path));
            var entries = core.recipeIndex().publicCatalog(
                    Set.copyOf(configured.getStringList("public-namespaces")),
                    Set.copyOf(configured.getStringList("public-permissions")));
            var version = Bukkit.getMinecraftVersion();
            var generated = GeneratedAssets.capture(CraftEngine.instance(), version);
            long captureBudgetNanos = Math.max(1L,
                    configured.getLong("export-work-budget-millis", 3L)) * 1_000_000L;
            capture(
                    generation,
                    catalog,
                    entries, 0, core.externalRecipes().snapshot().entries().size(),
                    captureBudgetNanos, progress,
                    snapshot -> {
                        String local = configured.getString("minecraft-client", "");
                        boolean accept = configured.getBoolean("accept-download");
                        io.submit(
                                () -> {
                                    boolean exported = false;
                                    try {
                                        progress.update("resources", 0, 0);
                                        Path vanilla =
                                                VanillaAssets.resolve(base, local, version, accept);
                                        if (configured.getBoolean("download-head-skins", false))
                                            VanillaAssets.headSkins(base, snapshot);
                                        var sources = new ArrayList<Path>();
                                        sources.addAll(packs);
                                        var sounds = new SiteSounds.Settings(version, configured.getString("minecraft-launcher", ""), accept, menuSounds);
                                        int missing = StaticSite.export(base, snapshot, vanilla, generated, sources, sounds, SiteBranding.read(configured), publication, progress);
                                        getLogger()
                                                .info(
                                                        "Exported "
                                                                + snapshot.recipes().size()
                                                                + " recipes to "
                                                                + base.resolve("site")
                                                                + (missing == 0
                                                                        ? ""
                                                                        : " ("
                                                                                + missing
                                                                                + " missing assets;"
                                                                                + " see data/missing-assets.txt)"));
                                        exported = true;
                                    } catch (Exception ex) {
                                        getLogger()
                                                .log(Level.SEVERE, "Static site export failed", ex);
                                    } finally {
                                        progress.finish(exported);
                                        boolean publish = exported && configured.getBoolean("ftp.enabled", false);
                                        if (isEnabled())
                                            Bukkit.getGlobalRegionScheduler()
                                                    .execute(this, () -> {
                                                        if (publish) publishSite(configured);
                                                        requests.finish(false);
                                                        exportIfReady();
                                                    });
                                    }
                                });
                    });
        } catch (RuntimeException | LinkageError ex) {
            failed(ex);
        }
    }

    private void publishSite(YamlConfiguration config) {
        var progress = WebProgress.begin(core, "web-ftp", "prepare");
        ftpProgress = progress;
        // The export executor takes this snapshot before it can replace the site again.
        io.submit(() -> {
            try {
                ftpDeployments.submit(base.resolve("site"), FtpSettings.read(config), progress);
            } catch (java.io.IOException | RuntimeException ex) {
                progress.finish(false);
                getLogger().warning("Could not queue FTP publication: " + ex.getMessage());
            }
        });
    }

    private void capture(
            RecipeIndex.CatalogVersion generation, Catalog catalog, PublicRecipeCatalog entries,
            int processed, int total, long budgetNanos, WebProgress progress,
            Consumer<CatalogSnapshot> complete) {
        try {
            if (core.isReloadInProgress() || !generation.equals(core.recipeIndex().catalogVersion()) || !core.externalRecipes().sourcesSettled()
                    || core.externalRecipes().loadInProgress()) {
                progress.update("web-wait", 0, 0);
                requests.finish(true);
                return;
            }
            long end = System.nanoTime() + budgetNanos;
            while (catalog.advance(entries)) {
                processed++;
                if (System.nanoTime() >= end) {
                    int next = processed;
                    progress.update("web-collect", processed, total);
                    Bukkit.getGlobalRegionScheduler()
                            .runDelayed(
                                    this,
                                    task -> capture(generation, catalog, entries, next, total,
                                            budgetNanos, progress, complete),
                                    1);
                    return;
                }
            }
            progress.update("web-collect", processed, total);
            catalog.finish(entries);
            complete.accept(catalog.snapshot());
        } catch (RuntimeException | LinkageError ex) {
            failed(ex);
        }
    }

    private void failed(Throwable ex) {
        exportProgress.finish(false);
        requests.finish(false);
        getLogger().log(Level.SEVERE, "Could not capture recipe index", ex);
    }

    @Override
    public void onDisable() {
        Bukkit.getGlobalRegionScheduler().cancelTasks(this);
        settingsProgress.finish(false);
        exportProgress.finish(false);
        ftpProgress.finish(false);
        io.shutdownNow();
        if (http != null) http.close();
        ftpDeployments.close();
    }
}
