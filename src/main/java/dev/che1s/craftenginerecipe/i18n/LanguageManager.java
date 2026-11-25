package dev.che1s.craftenginerecipe.i18n;

import dev.che1s.craftenginerecipe.config.YamlDefaultsUpdater;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 每次重载只加载一次翻译。渲染消息时不会再读取文件。
 *
 * <p>内置语言提供基础键，磁盘文件允许服主覆盖文本或补充其他语言；
 * 选择非英文语言时仍以英文内置资源补齐缺失项。</p>
 */
public final class LanguageManager {
    public static final String DEFAULT_LOCALE = "en_US";
    private static final List<String> BUILT_INS = List.of(
            "en_US", "zh_CN", "zh_TW", "ja_JP", "ko_KR",
            "de_DE", "fr_FR", "es_ES", "ru_RU");
    private static final Pattern ARGUMENT = Pattern.compile("\\{([a-zA-Z0-9_-]+)}");
    /** 已发布的旧默认值按语言记录；相同文本才允许迁移，不能按文件名或颜色猜测。 */
    private static final Map<String, Map<String, String>> LEGACY_INTERFACE_DEFAULTS = Map.ofEntries(
            Map.entry("en_US", Map.ofEntries(
                    Map.entry("ui.management.categories-name", "<#D8B278>categories.yml</#D8B278>"),
                    Map.entry("ui.management.categories-lore", "<#B8C0CC>Manage applied namespaces and custom buttons</#B8C0CC>"),
                    Map.entry("ui.management.unapplied-name", "<#D8B278>categories-unapplied.yml</#D8B278>"),
                    Map.entry("ui.management.unapplied-nav-lore", "<#B8C0CC>Review, edit and apply entries not yet present in the active menu</#B8C0CC>"),
                    Map.entry("ui.management.workstations-name", "<#D8B278>workstations.yml</#D8B278>"),
                    Map.entry("ui.management.workstations-lore", "<#B8C0CC>Adjust workstation and custom button display order</#B8C0CC>"),
                    Map.entry("ui.management.integrations-name", "<#D8B278>integrations.yml</#D8B278>"),
                    Map.entry("ui.management.integrations-lore", "<#B8C0CC>Configure special support for plugins and resource packs</#B8C0CC>"),
                    Map.entry("ui.management.menu-packs-name", "<#D8B278>menu-packs</#D8B278>"),
                    Map.entry("ui.management.menu-packs-lore", "<#B8C0CC>Supported menu packs and their current availability</#B8C0CC>"),
                    Map.entry("ui.management.config-name", "<#D8B278>config.yml</#D8B278>"),
                    Map.entry("ui.management.config-lore", "<#B8C0CC>Configure language, data sources, search, hotkeys and workflow behavior</#B8C0CC>"),
                    Map.entry("ui.common.no-recipe", "<#B8C0CC>This item has no recipes</#B8C0CC>"),
                    Map.entry("ui.common.no-usage", "<#B8C0CC>This item has no uses</#B8C0CC>"),
                    Map.entry("ui.search.result-title", "<bold><#374151>Search Results</#374151> <#465D70>»</#465D70> <#293341><keyword></#293341></bold>")
            )),
            Map.entry("zh_CN", Map.ofEntries(
                    Map.entry("ui.management.categories-name", "<#D8B278>categories.yml</#D8B278>"),
                    Map.entry("ui.management.categories-lore", "<#B8C0CC>管理已应用的命名空间与自定义按钮</#B8C0CC>"),
                    Map.entry("ui.management.unapplied-name", "<#D8B278>categories-unapplied.yml</#D8B278>"),
                    Map.entry("ui.management.unapplied-nav-lore", "<#B8C0CC>检查、编辑并应用尚未进入正式菜单的条目</#B8C0CC>"),
                    Map.entry("ui.management.workstations-name", "<#D8B278>workstations.yml</#D8B278>"),
                    Map.entry("ui.management.workstations-lore", "<#B8C0CC>调整合成器与自定义按钮的显示顺序</#B8C0CC>"),
                    Map.entry("ui.management.integrations-name", "<#D8B278>integrations.yml</#D8B278>"),
                    Map.entry("ui.management.integrations-lore", "<#B8C0CC>配置插件与资源包的特别适配</#B8C0CC>"),
                    Map.entry("ui.management.menu-packs-name", "<#D8B278>menu-packs</#D8B278>"),
                    Map.entry("ui.management.menu-packs-lore", "<#B8C0CC>当前支持的菜单包及其启用状态</#B8C0CC>"),
                    Map.entry("ui.management.config-name", "<#D8B278>config.yml</#D8B278>"),
                    Map.entry("ui.management.config-lore", "<#B8C0CC>配置语言、数据来源、搜索、快捷键与流程行为</#B8C0CC>"),
                    Map.entry("ui.common.no-recipe", "<#B8C0CC>该物品暂无配方</#B8C0CC>"),
                    Map.entry("ui.common.no-usage", "<#B8C0CC>该物品暂无用途</#B8C0CC>"),
                    Map.entry("ui.search.result-title", "<bold><#374151>搜索结果</#374151> <#465D70>»</#465D70> <#293341><keyword></#293341></bold>")
            )),
            Map.entry("zh_TW", Map.ofEntries(
                    Map.entry("ui.management.categories-name", "<#D8B278>categories.yml</#D8B278>"),
                    Map.entry("ui.management.categories-lore", "<#B8C0CC>管理已應用的名稱空間與自定義按鈕</#B8C0CC>"),
                    Map.entry("ui.management.unapplied-name", "<#D8B278>categories-unapplied.yml</#D8B278>"),
                    Map.entry("ui.management.unapplied-nav-lore", "<#B8C0CC>檢查、編輯並應用尚未進入正式選單的條目</#B8C0CC>"),
                    Map.entry("ui.management.workstations-name", "<#D8B278>workstations.yml</#D8B278>"),
                    Map.entry("ui.management.workstations-lore", "<#B8C0CC>調整合成器與自定義按鈕的顯示順序</#B8C0CC>"),
                    Map.entry("ui.management.integrations-name", "<#D8B278>integrations.yml</#D8B278>"),
                    Map.entry("ui.management.integrations-lore", "<#B8C0CC>配置外掛與資源包的特別適配</#B8C0CC>"),
                    Map.entry("ui.management.menu-packs-name", "<#D8B278>menu-packs</#D8B278>"),
                    Map.entry("ui.management.menu-packs-lore", "<#B8C0CC>目前支援的選單包及其啟用狀態</#B8C0CC>"),
                    Map.entry("ui.management.config-name", "<#D8B278>config.yml</#D8B278>"),
                    Map.entry("ui.management.config-lore", "<#B8C0CC>配置語言、資料來源、搜尋、快捷鍵與流程行為</#B8C0CC>"),
                    Map.entry("ui.common.no-recipe", "<#B8C0CC>該物品暫無配方</#B8C0CC>"),
                    Map.entry("ui.common.no-usage", "<#B8C0CC>該物品暫無用途</#B8C0CC>"),
                    Map.entry("ui.search.result-title", "<bold><#374151>搜尋結果</#374151> <#465D70>»</#465D70> <#293341><keyword></#293341></bold>")
            )),
            Map.entry("ja_JP", Map.ofEntries(
                    Map.entry("ui.management.categories-name", "<#D8B278>categories.yml</#D8B278>"),
                    Map.entry("ui.management.categories-lore", "<#B8C0CC>適用された名前空間とカスタム ボタンを管理する</#B8C0CC>"),
                    Map.entry("ui.management.unapplied-name", "<#D8B278>カテゴリ-未適用.yml</#D8B278>"),
                    Map.entry("ui.management.unapplied-nav-lore", "<#B8C0CC>アクティブなメニューにまだ存在しないエントリを確認、編集、適用する</#B8C0CC>"),
                    Map.entry("ui.management.workstations-name", "<#D8B278>workstations.yml</#D8B278>"),
                    Map.entry("ui.management.workstations-lore", "<#B8C0CC>ワークステーションとカスタム ボタンの表示順序を調整</#B8C0CC>"),
                    Map.entry("ui.management.integrations-name", "<#D8B278>integrations.yml</#D8B278>"),
                    Map.entry("ui.management.integrations-lore", "<#B8C0CC>プラグインとリソース パックの特別サポートを構成する</#B8C0CC>"),
                    Map.entry("ui.management.menu-packs-name", "<#D8B278>menu-packs</#D8B278>"),
                    Map.entry("ui.management.menu-packs-lore", "<#B8C0CC>利用可能なメニューパックと有効状態</#B8C0CC>"),
                    Map.entry("ui.management.config-name", "<#D8B278>config.yml</#D8B278>"),
                    Map.entry("ui.management.config-lore", "<#B8C0CC>言語、データ ソース、検索、ホットキー、ワークフロー動作を構成する</#B8C0CC>"),
                    Map.entry("ui.common.no-recipe", "<#B8C0CC>このアイテムにはレシピがありません</#B8C0CC>"),
                    Map.entry("ui.common.no-usage", "<#B8C0CC>このアイテムには用途がありません</#B8C0CC>"),
                    Map.entry("ui.search.result-title", "<bold><#374151>検索結果</#374151> <#465D70>»</#465D70> <#293341><keyword></#293341></bold>")
            )),
            Map.entry("ko_KR", Map.ofEntries(
                    Map.entry("ui.management.categories-name", "<#D8B278>categories.yml</#D8B278>"),
                    Map.entry("ui.management.categories-lore", "<#B8C0CC>적용된 네임스페이스 및 사용자 정의 버튼 관리</#B8C0CC>"),
                    Map.entry("ui.management.unapplied-name", "<#D8B278>카테고리-미적용.yml</#D8B278>"),
                    Map.entry("ui.management.unapplied-nav-lore", "<#B8C0CC>활성 메뉴에 아직 없는 항목을 검토, 편집 및 적용합니다.</#B8C0CC>"),
                    Map.entry("ui.management.workstations-name", "<#D8B278>workstations.yml</#D8B278>"),
                    Map.entry("ui.management.workstations-lore", "<#B8C0CC>워크스테이션 및 사용자 정의 버튼 표시 순서 조정</#B8C0CC>"),
                    Map.entry("ui.management.integrations-name", "<#D8B278>integrations.yml</#D8B278>"),
                    Map.entry("ui.management.integrations-lore", "<#B8C0CC>플러그인 및 리소스 팩에 대한 특별 지원 구성</#B8C0CC>"),
                    Map.entry("ui.management.menu-packs-name", "<#D8B278>menu-packs</#D8B278>"),
                    Map.entry("ui.management.menu-packs-lore", "<#B8C0CC>지원되는 메뉴 팩과 현재 활성화 상태</#B8C0CC>"),
                    Map.entry("ui.management.config-name", "<#D8B278>config.yml</#D8B278>"),
                    Map.entry("ui.management.config-lore", "<#B8C0CC>언어, 데이터 소스, 검색, 단축키 및 워크플로 동작 구성</#B8C0CC>"),
                    Map.entry("ui.common.no-recipe", "<#B8C0CC>이 항목에는 레시피가 없습니다.</#B8C0CC>"),
                    Map.entry("ui.common.no-usage", "<#B8C0CC>이 항목은 용도가 없습니다.</#B8C0CC>"),
                    Map.entry("ui.search.result-title", "<bold><#374151>검색 결과</#374151> <#465D70>»</#465D70> <#293341><keyword></#293341></bold>")
            )),
            Map.entry("de_DE", Map.ofEntries(
                    Map.entry("ui.management.categories-name", "<#D8B278>categories.yml</#D8B278>"),
                    Map.entry("ui.management.categories-lore", "<#B8C0CC>Angewandte Namespaces und benutzerdefinierte Schaltflächen verwalten</#B8C0CC>"),
                    Map.entry("ui.management.unapplied-name", "<#D8B278>categories-unapplied.yml</#D8B278>"),
                    Map.entry("ui.management.unapplied-nav-lore", "<#B8C0CC>Überprüfen, bearbeiten und übernehmen Sie Einträge, die noch nicht im aktiven Menü vorhanden sind</#B8C0CC>"),
                    Map.entry("ui.management.workstations-name", "<#D8B278>workstations.yml</#D8B278>"),
                    Map.entry("ui.management.workstations-lore", "<#B8C0CC>Anpassen der Reihenfolge der Workstation- und benutzerdefinierten Tastenanzeige</#B8C0CC>"),
                    Map.entry("ui.management.integrations-name", "<#D8B278>integrations.yml</#D8B278>"),
                    Map.entry("ui.management.integrations-lore", "<#B8C0CC>Konfigurieren Sie spezielle Unterstützung für Plugins und Ressourcenpakete</#B8C0CC>"),
                    Map.entry("ui.management.menu-packs-name", "<#D8B278>menu-packs</#D8B278>"),
                    Map.entry("ui.management.menu-packs-lore", "<#B8C0CC>Unterstützte Menüpakete und ihre aktuelle Verfügbarkeit</#B8C0CC>"),
                    Map.entry("ui.management.config-name", "<#D8B278>config.yml</#D8B278>"),
                    Map.entry("ui.management.config-lore", "<#B8C0CC>Konfigurieren Sie Sprache, Datenquellen, Suche, Hotkeys und Workflow-Verhalten</#B8C0CC>"),
                    Map.entry("ui.common.no-recipe", "<#B8C0CC>Dieser Artikel hat keine Rezepte</#B8C0CC>"),
                    Map.entry("ui.common.no-usage", "<#B8C0CC>Dieser Artikel hat keine Verwendung</#B8C0CC>"),
                    Map.entry("ui.search.result-title", "<bold><#374151>Suchergebnisse</#374151> <#465D70>»</#465D70> <#293341><keyword></#293341></bold>")
            )),
            Map.entry("fr_FR", Map.ofEntries(
                    Map.entry("ui.management.categories-name", "<#D8B278>categories.yml</#D8B278>"),
                    Map.entry("ui.management.categories-lore", "<#B8C0CC>Gérer les espaces de noms appliqués et les boutons personnalisés</#B8C0CC>"),
                    Map.entry("ui.management.unapplied-name", "<#D8B278>categories-unapplied.yml</#D8B278>"),
                    Map.entry("ui.management.unapplied-nav-lore", "<#B8C0CC>Rexaminer, modifier et appliquer les entrées qui ne sont pas encore présentes dans le menu actif</#B8C0CC>"),
                    Map.entry("ui.management.workstations-name", "<#D8B278>postes de travail.yml</#D8B278>"),
                    Map.entry("ui.management.workstations-lore", "<#B8C0CC>Ajuster le poste de travail et l'ordre d'affichage des boutons personnalisés</#B8C0CC>"),
                    Map.entry("ui.management.integrations-name", "<#D8B278>integrations.yml</#D8B278>"),
                    Map.entry("ui.management.integrations-lore", "<#B8C0CC>Configurer la prise en charge spéciale des plugins et des packs de ressources</#B8C0CC>"),
                    Map.entry("ui.management.menu-packs-name", "<#D8B278>menu-packs</#D8B278>"),
                    Map.entry("ui.management.menu-packs-lore", "<#B8C0CC>Packs de menus pris en charge et leur disponibilité actuelle</#B8C0CC>"),
                    Map.entry("ui.management.config-name", "<#D8B278>config.yml</#D8B278>"),
                    Map.entry("ui.management.config-lore", "<#B8C0CC>Configurer la langue, les sources de données, la recherche, les raccourcis clavier et le comportement du flux de travail</#B8C0CC>"),
                    Map.entry("ui.common.no-recipe", "<#B8C0CC>Cet article ne contient aucune recette</#B8C0CC>"),
                    Map.entry("ui.common.no-usage", "<#B8C0CC>Cet article n'a aucune utilité</#B8C0CC>"),
                    Map.entry("ui.search.result-title", "<bold><#374151>Résultats de recherche</#374151> <#465D70>»</#465D70> <#293341><keyword></#293341></bold>")
            )),
            Map.entry("es_ES", Map.ofEntries(
                    Map.entry("ui.management.categories-name", "<#D8B278>categorías.yml</#D8B278>"),
                    Map.entry("ui.management.categories-lore", "<#B8C0CC>Administrar espacios de nombres aplicados y botones personalizados</#B8C0CC>"),
                    Map.entry("ui.management.unapplied-name", "<#D8B278>categorías-no aplicadas.yml</#D8B278>"),
                    Map.entry("ui.management.unapplied-nav-lore", "<#B8C0CC>Revisar, editar y aplicar entradas que aún no están presentes en el menú activo</#B8C0CC>"),
                    Map.entry("ui.management.workstations-name", "<#D8B278>estaciones de trabajo.yml</#D8B278>"),
                    Map.entry("ui.management.workstations-lore", "<#B8C0CC>Ajustar el orden de visualización de la estación de trabajo y los botones personalizados</#B8C0CC>"),
                    Map.entry("ui.management.integrations-name", "<#D8B278>integraciones.yml</#D8B278>"),
                    Map.entry("ui.management.integrations-lore", "<#B8C0CC>Configurar soporte especial para complementos y paquetes de recursos</#B8C0CC>"),
                    Map.entry("ui.management.menu-packs-name", "<#D8B278>menu-packs</#D8B278>"),
                    Map.entry("ui.management.menu-packs-lore", "<#B8C0CC>Paquetes de menús compatibles y su disponibilidad actual</#B8C0CC>"),
                    Map.entry("ui.management.config-name", "<#D8B278>config.yml</#D8B278>"),
                    Map.entry("ui.management.config-lore", "<#B8C0CC>Configurar idioma, fuentes de datos, búsqueda, teclas de acceso rápido y comportamiento del flujo de trabajo</#B8C0CC>"),
                    Map.entry("ui.common.no-recipe", "<#B8C0CC>Este artículo no tiene recetas</#B8C0CC>"),
                    Map.entry("ui.common.no-usage", "<#B8C0CC>Este artículo no tiene usos</#B8C0CC>"),
                    Map.entry("ui.search.result-title", "<bold><#374151>Resultados de la búsqueda</#374151> <#465D70>»</#465D70> <#293341><keyword></#293341></bold>")
            )),
            Map.entry("ru_RU", Map.ofEntries(
                    Map.entry("ui.management.categories-name", "<#D8B278>categories.yml</#D8B278>"),
                    Map.entry("ui.management.categories-lore", "<#B8C0CC>Управление прикладными пространствами имен и пользовательскими кнопками</#B8C0CC>"),
                    Map.entry("ui.management.unapplied-name", "<#D8B278>categories-unapplied.yml</#D8B278>"),
                    Map.entry("ui.management.unapplied-nav-lore", "<#B8C0CC>Просмотр, редактирование и применение записей, которых еще нет в активном меню</#B8C0CC>"),
                    Map.entry("ui.management.workstations-name", "<#D8B278>workstations.yml</#D8B278>"),
                    Map.entry("ui.management.workstations-lore", "<#B8C0CC>Настройка рабочей станции и порядка отображения пользовательских кнопок</#B8C0CC>"),
                    Map.entry("ui.management.integrations-name", "<#D8B278>integrations.yml</#D8B278>"),
                    Map.entry("ui.management.integrations-lore", "<#B8C0CC>Настроить специальную поддержку плагинов и пакетов ресурсов</#B8C0CC>"),
                    Map.entry("ui.management.menu-packs-name", "<#D8B278>menu-packs</#D8B278>"),
                    Map.entry("ui.management.menu-packs-lore", "<#B8C0CC>Поддерживаемые пакеты меню и их текущая доступность</#B8C0CC>"),
                    Map.entry("ui.management.config-name", "<#D8B278>config.yml</#D8B278>"),
                    Map.entry("ui.management.config-lore", "<#B8C0CC>Настройка языка, источников данных, поиска, горячих клавиш и поведения рабочего процесса</#B8C0CC>"),
                    Map.entry("ui.common.no-recipe", "<#B8C0CC>У этого предмета нет рецептов</#B8C0CC>"),
                    Map.entry("ui.common.no-usage", "<#B8C0CC>Этот предмет не используется</#B8C0CC>"),
                    Map.entry("ui.search.result-title", "<bold><#374151>Результаты поиска</#374151> <#465D70>»</#465D70> <#293341><keyword></#293341></bold>")
            )));
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private final Path directory;
    private final Function<String, InputStream> resources;
    private final Logger logger;
    private final IntegrationLanguageManager integrations;
    private final Map<String, Map<String, Object>> bundled = new LinkedHashMap<>();
    private volatile Map<String, Bundle> prepared = Map.of();
    private volatile String serverLocale = "en_US";

    public LanguageManager(Path dataFolder, Function<String, InputStream> resources, Logger logger) {
        this.directory = dataFolder.resolve("lang");
        this.resources = resources;
        this.logger = logger;
        this.integrations = new IntegrationLanguageManager(dataFolder, resources, logger);
        for (String locale : BUILT_INS) {
            try (InputStream stream = resources.apply("lang/" + locale + ".yml")) {
                if (stream == null) throw new IllegalStateException("Missing bundled language: " + locale);
                this.bundled.put(locale, read(new InputStreamReader(stream, StandardCharsets.UTF_8)));
            } catch (IOException | InvalidConfigurationException | RuntimeException e) {
                throw new IllegalStateException("Cannot load bundled language: " + locale, e);
            }
        }
        this.prepared = Map.of(
                "en_US", new Bundle("en_US", this.bundled.get("en_US")),
                "zh_CN", new Bundle("zh_CN", this.bundled.get("zh_CN")));
    }

    public void load(String requested) {
        try {
            Files.createDirectories(this.directory);
            for (String locale : BUILT_INS) {
                Path file = this.directory.resolve(locale + ".yml");
                if (Files.notExists(file)) {
                    try (InputStream stream = this.resources.apply("lang/" + locale + ".yml")) {
                        if (stream == null) throw new IllegalStateException("Missing bundled language: " + locale);
                        Files.copy(stream, file);
                    }
                } else {
                    try (InputStream stream = this.resources.apply("lang/" + locale + ".yml")) {
                        // 仅补齐新版本新增的键，避免覆盖服主已有的自定义翻译。
                        YamlDefaultsUpdater.update(file, stream);
                    } catch (IOException | InvalidConfigurationException | RuntimeException e) {
                        this.logger.warning(this.text("logs.language-update-failed", "file", file.toString(),
                                "error", error(e)));
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            this.logger.warning(this.text("logs.language-save-failed", "error", error(e)));
        }

        String locale = supportedLocale(requested);
        if (!Objects.equals(normalizeLocale(requested), locale)) {
            this.logger.warning(this.text("logs.language-unknown", "locale", String.valueOf(requested)));
        }
        Map<String, Bundle> loaded = new LinkedHashMap<>();
        for (String candidate : BUILT_INS) {
            // 英文基础集保证缺失键仍可读；当前语言与磁盘内容依次覆盖。
            Map<String, Object> values = new LinkedHashMap<>(this.bundled.get("en_US"));
            values.putAll(this.bundled.getOrDefault(candidate, Map.of()));
            Path file = this.directory.resolve(candidate + ".yml");
            if (Files.isRegularFile(file)) {
                try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    values.putAll(this.migrateInterfaceDefaults(candidate, read(reader)));
                } catch (IOException | InvalidConfigurationException | RuntimeException e) {
                    this.logger.warning(this.text("logs.language-read-failed",
                            "file", file.toString(), "error", error(e)));
                }
            }
            loaded.put(candidate, new Bundle(candidate, Map.copyOf(values)));
        }
        this.prepared = Map.copyOf(loaded);
        this.serverLocale = locale;
        this.integrations.load(locale);
    }

    public void loadAuto() {
        this.load(detectServerLocale(Locale.getDefault()));
    }

    private static Map<String, Object> read(java.io.Reader reader) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(reader);
        Map<String, Object> values = new LinkedHashMap<>();
        for (var entry : yaml.getValues(true).entrySet()) {
            if (entry.getValue() instanceof String value) {
                values.put(entry.getKey(), normalizeCommandUsage(entry.getKey(), value));
            } else if (entry.getValue() instanceof List<?> list
                    && list.stream().allMatch(String.class::isInstance)) {
                values.put(entry.getKey(), List.copyOf(list));
            }
        }
        return Map.copyOf(values);
    }

    /** 仅迁移与对应语言旧内置值完全相同的界面文案，保留自定义文本和空值。 */
    private Map<String, Object> migrateInterfaceDefaults(String locale, Map<String, Object> values) {
        Map<String, Object> migrated = new LinkedHashMap<>(values);
        Map<String, Object> defaults = this.bundled.getOrDefault(locale, Map.of());
        LEGACY_INTERFACE_DEFAULTS.getOrDefault(locale, Map.of()).forEach((key, oldDefault) -> {
            if (Objects.equals(values.get(key), oldDefault) && defaults.containsKey(key)) {
                migrated.put(key, defaults.get(key));
            }
        });
        return Map.copyOf(migrated);
    }

    /** 旧磁盘帮助仅在内存中更新命令路径，保留服主的文案、颜色及原文件。 */
    private static String normalizeCommandUsage(String key, String value) {
        return switch (key) {
            case "messages.manage-usage" -> value.replace("/cer manage menu ", "/cer manage menu-packs ")
                    .replace("|menu]", "]");
            case "messages.menu-default-usage", "messages.menu-enable-usage", "messages.menu-disable-usage" ->
                    value.replace("/cer manage menu ", "/cer manage menu-packs ");
            default -> value;
        };
    }

    static String normalizeLocale(String requested) {
        if (requested == null) return "en_US";
        String value = requested.trim().replace('-', '_');
        if (value.equalsIgnoreCase("zh_CN")) return "zh_CN";
        if (value.equalsIgnoreCase("en_US")) return "en_US";
        return value.matches("[A-Za-z][A-Za-z0-9_]{0,31}") ? value : null;
    }

    public String locale() {
        return this.serverLocale;
    }

    public static List<String> supportedLocales() {
        return BUILT_INS;
    }

    public static String detectServerLocale(Locale locale) {
        Locale effective = locale == null ? Locale.getDefault() : locale;
        String language = effective.getLanguage();
        if ("zh".equalsIgnoreCase(language)) {
            String country = effective.getCountry();
            return country.equalsIgnoreCase("TW") || country.equalsIgnoreCase("HK")
                    || country.equalsIgnoreCase("MO") ? "zh_TW" : "zh_CN";
        }
        String selected = normalizeSupportedLocale(language);
        return selected == null ? DEFAULT_LOCALE : selected;
    }

    public static String supportedLocale(String requested) {
        String selected = normalizeSupportedLocale(requested);
        return selected == null ? DEFAULT_LOCALE : selected;
    }

    /** 返回受支持的规范语言代码；没有匹配的已安装语言时返回 null。 */
    public static String normalizeSupportedLocale(String requested) {
        if (requested == null || requested.isBlank()) return null;
        String normalized = normalizeLocale(requested);
        if (normalized == null) return null;
        for (String locale : BUILT_INS) {
            if (locale.equalsIgnoreCase(normalized)) return locale;
        }
        String[] parts = normalized.split("_", 2);
        String language = parts[0];
        String region = parts.length > 1 ? parts[1] : "";
        if ("zh".equals(language)) {
            return region.equals("tw") || region.equals("hk") || region.equals("mo")
                    ? "zh_TW" : "zh_CN";
        }
        return switch (language) {
            case "en" -> "en_US";
            case "ja" -> "ja_JP";
            case "ko" -> "ko_KR";
            case "de" -> "de_DE";
            case "fr" -> "fr_FR";
            case "es" -> "es_ES";
            case "ru" -> "ru_RU";
            default -> null;
        };
    }

    public Localized view(String requested) {
        String locale = supportedLocale(requested);
        Bundle bundle = this.prepared.getOrDefault(locale,
                new Bundle(locale, this.bundled.getOrDefault(locale, Map.of())));
        return new Localized(bundle.locale(), bundle.values(), this.integrations.view(locale));
    }

    public String integrationText(String source, String key, Object... arguments) {
        return this.view(this.serverLocale).integrationText(source, key, arguments);
    }

    public void setExtensionLanguageResources(
            BiFunction<String, String, InputStream> resources) {
        this.integrations.setExtensionResources(resources);
    }

    public void setIntegrationSources(java.util.Collection<String> sources) {
        this.integrations.setSources(sources);
    }

    public List<String> integrationList(String source, String key) {
        return this.view(this.serverLocale).integrationList(source, key);
    }

    public String text(String key, String... arguments) {
        return this.view(this.serverLocale).text(key, arguments);
    }

    /** 缺失翻译时使用调用方提供的可读兜底，避免把内部语言键直接展示给玩家。 */
    public String textOr(String key, String fallback, String... arguments) {
        return this.view(this.serverLocale).textOr(key, fallback, arguments);
    }

    public List<String> list(String key) {
        return this.view(this.serverLocale).list(key);
    }

    public Component component(String key, String... arguments) {
        return this.view(this.serverLocale).component(key, arguments);
    }

    public Component componentWith(String key, String argument, Component replacement,
                                   String... arguments) {
        return this.view(this.serverLocale).componentWith(key, argument, replacement, arguments);
    }

    public Component componentOr(String key, String fallback, String... arguments) {
        return this.view(this.serverLocale).componentOr(key, fallback, arguments);
    }

    public Component message(String key, String... arguments) {
        return this.view(this.serverLocale).message(key, arguments);
    }

    private static Component render(String template, String... arguments) {
        return render(template, Map.of(), arguments);
    }

    private static Component render(String template, Map<String, Component> componentArguments,
                                    String... arguments) {
        Map<String, String> replacements = arguments(arguments);
        return MINI.deserialize(template).replaceText(builder -> builder.match(ARGUMENT)
                .replacement((match, ignored) -> {
                    String name = match.group(1);
                    Component replacement = componentArguments.get(name);
                    return replacement != null ? replacement
                            : Component.text(replacements.getOrDefault(name, match.group()));
                }));
    }

    static String format(String template, String... arguments) {
        Map<String, String> replacements = arguments(arguments);
        Matcher matcher = ARGUMENT.matcher(template);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(result, Matcher.quoteReplacement(
                    replacements.getOrDefault(matcher.group(1), matcher.group())));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static Map<String, String> arguments(String... arguments) {
        Map<String, String> values = new LinkedHashMap<>();
        for (int i = 0; i + 1 < arguments.length; i += 2) {
            values.put(arguments[i], Objects.toString(arguments[i + 1], ""));
        }
        return values;
    }

    public String uiText(FileConfiguration config, String path) {
        return this.view(this.serverLocale).uiText(config, path);
    }

    public List<String> uiList(FileConfiguration config, String path) {
        return this.view(this.serverLocale).uiList(config, path);
    }

    private static String error(Exception error) {
        return Objects.toString(error.getMessage(), error.getClass().getSimpleName());
    }

    private record Bundle(String locale, Map<String, Object> values) {}

    public static final class Localized {
        private final String locale;
        private final Map<String, Object> values;
        private final IntegrationLanguageManager.Localized integrations;

        private Localized(String locale, Map<String, Object> values,
                          IntegrationLanguageManager.Localized integrations) {
            this.locale = locale;
            this.values = values;
            this.integrations = integrations;
        }

        public String locale() {
            return this.locale;
        }

        public String integrationText(String source, String key, Object... arguments) {
            return this.integrations.text(source, key, arguments);
        }

        public List<String> integrationList(String source, String key) {
            return this.integrations.list(source, key);
        }

        public String text(String key, String... arguments) {
            Object value = this.values.get(key);
            return format(value instanceof String string ? string : key, arguments);
        }

        public String textOr(String key, String fallback, String... arguments) {
            Object value = this.values.get(key);
            return format(value instanceof String string ? string : fallback, arguments);
        }

        public List<String> list(String key) {
            Object value = this.values.get(key);
            if (!(value instanceof List<?> list)) return List.of();
            return list.stream().map(String.class::cast).toList();
        }

        public Component component(String key, String... arguments) {
            return render(this.text(key), arguments);
        }

        public Component componentWith(String key, String argument, Component replacement,
                                       String... arguments) {
            return render(this.text(key), Map.of(argument, replacement), arguments);
        }

        public Component componentOr(String key, String fallback, String... arguments) {
            Object value = this.values.get(key);
            return render(value instanceof String string ? string : fallback, arguments);
        }

        public Component message(String key, String... arguments) {
            return render(this.text("prefix") + this.text(key), arguments);
        }

        public String uiText(FileConfiguration config, String path) {
            Object value = config.get(path);
            return value instanceof String text ? text : this.text("ui." + path);
        }

        public List<String> uiList(FileConfiguration config, String path) {
            Object value = config.get(path);
            if (value instanceof List<?> list && list.stream().allMatch(String.class::isInstance)) {
                return list.stream().map(String.class::cast).toList();
            }
            return this.list("ui." + path);
        }
    }
}
