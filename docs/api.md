# CraftEngineRecipe 配方展示 API

CER 是配方浏览器，API 只发布配方页面，不会替来源插件注册可执行合成逻辑。使用前，来源插件仍须通过 CraftEngine 或其他配方管理器注册真正的合成行为。

需要读取第三方插件内部配方、并参与 CER 的“来源启用 → 首次导出”流程时，请使用 [配方来源扩展](../EXTENSIONS.md)。本文 API 适合来源插件自己已经整理好展示数据的场景。

来源插件的 `plugin.yml` 应包含 `depend: [CraftEngineRecipe]` 或 `softdepend: [CraftEngineRecipe]`，并使用与服务器端 CER 一致的 JAR 编译。

## 注册配方

```java
import dev.che1s.craftenginerecipe.api.ApiItem;
import dev.che1s.craftenginerecipe.api.ApiNote;
import dev.che1s.craftenginerecipe.api.ApiRecipe;
import dev.che1s.craftenginerecipe.api.CerRecipeApi;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import org.bukkit.Bukkit;

import java.util.List;
import java.util.Map;

CerRecipeApi api = Bukkit.getServicesManager().load(CerRecipeApi.class);
if (api == null) {
    getLogger().warning("CraftEngineRecipe API is unavailable");
    return;
}

LocalizedText stationName = LocalizedText.of(Map.of(
        "zh_CN", "<gold>我的料理锅</gold>",
        "en_US", "<gold>My Cooking Pot</gold>"));
ApiRecipe soup = new ApiRecipe(
        "tomato_soup", // 来源内稳定、唯一的配方 ID
        new ApiItem("minecraft:cauldron", stationName),
        List.of(
                new ApiItem("minecraft:carrot", LocalizedText.of(Map.of(
                        "zh_CN", "胡萝卜", "en_US", "Carrot")), List.of(), 2),
                new ApiItem("minecraft:bowl")),
        List.of(new ApiItem("minecraft:mushroom_stew", LocalizedText.of(Map.of(
                "zh_CN", "番茄汤", "en_US", "Tomato Soup")))),
        new ApiNote(LocalizedText.of(Map.of(
                "zh_CN", "<gray>备注", "en_US", "<gray>Note")),
                List.of(LocalizedText.of(Map.of(
                        "zh_CN", "<yellow>小火慢炖",
                        "en_US", "<yellow>Simmer gently"))))
);

CerRecipeApi.Registration registration =
        api.register(this, "my_plugin", List.of(soup));
```

需要更新时调用 `registration.replace(recipes)`；来源插件禁用时 CER 会自动清除它的数据，也可以主动调用 `registration.unregister()` 或 `registration.close()`。

## 管理员通知

`indexing.notify-admins-on-api-register` 默认为 `true`。通过 API 首次注册、配方数量发生变化或注销来源时，CER 会通知在线管理员：

```text
[CER] 检测到通过 API 接入的配方来源：WoodworkingSaw
命名空间：woodworking
已接入 24 条配方，索引构建完成。
```

仅修改名称、Lore 等内容但配方数量不变时不会重复通知，避免来源插件频繁执行 `replace()` 时刷屏。没有管理员在线时不会补发历史通知；API 注册不参与 Farmer's Delight、Kaleidoscope Cookery、CustomCrops 的“支持 / 不支持”询问。

## 数据要求

- 产物与工作站必须提供。原料和备注可以省略。
- 一个 API 配方包含任意数量的原料和产物、一个工作站、最多一个备注。
- `ApiItem` 的第四个参数是显示数量，省略旧构造器时默认为 `1`。
- 配方 ID 只允许小写字母、数字、`/`、`_`、`.`、`-`，并在来源命名空间内唯一。
- 物品 ID 必须是 `namespace:path` 形式。`minecraft:*` 和 `craftengine:*` 可直接解析图标；只有 ID、没有 CER 可解析图标的第三方物品会显示占位图标。
- `name`、`lore` 接受 MiniMessage。语言键支持 `en_US`、`zh_CN`、`zh_TW`、`ja_JP`、`ko_KR`、`de_DE`、`fr_FR`、`es_ES`、`ru_RU`，缺失时依次尝试同语言族、`en_US`、`*` 和首个文本。
- CER 使用服务端 Locale 构建共享 API 索引：支持的语言会解析到对应 locale，未知语言回退 `en_US`；服务端语言变化并重载后，已有 API 注册会重新构建索引。
- API 注册线程安全，索引会在服务器全局调度器上刷新。

## `cer_api_gui` 固定布局

槽位从 `0` 开始：

| 内容 | 行/列 | 槽位 |
| --- | --- | --- |
| 工作站 | 第 1 行第 5 列 | `4` |
| 原料区 | 第 2–5 行第 1–4 列 | `9–12`、`18–21`、`27–30`、`36–39` |
| 产物区 | 第 2–5 行第 6–9 列 | `14–17`、`23–26`、`32–35`、`41–44` |
| 备注 | 第 4 行第 5 列 | `31` |
| 上一页 / 返回 / 下一页 | 第 6 行 | `45` / `48` / `53` |

每页最多显示 16 个原料和 16 个产物。超过时会自动分页，备注在每页保留；翻页到边界后会继续切换同一物品的其他配方。
