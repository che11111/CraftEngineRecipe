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

## 重载完成事件

其他插件可以监听 Bukkit 事件 `dev.che1s.craftenginerecipe.api.event.CerReloadCompleteEvent`。当指令或管理页面触发的重载成功完成后，CER 在全局调度线程发出事件。`event.getScope()` 返回 `ALL`、`CONFIG` 或 `RECIPE`。需要配方索引的插件可在此时读取最新目录，并异步处理文件写入。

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
- `ApiItem` 接受原版和 CraftEngine 物品的 `namespace:path`、完整地址 `cer-item:<物品来源>/<来源中的物品 ID>`。例如 `cer-item:slimefun/ENHANCED_CRAFTING_TABLE` 保留 Slimefun 来源及大小写。此类第三方物品用作工作站图标时，若原 ID 不符合 `namespace:path` 规则，CER 会将来源和原 ID 编码成可逆的工作站目录键。配方原料、产物与背包查询均应用 `item-aliases`。
- `name`、`lore` 接受 MiniMessage。语言键支持 `en_US`、`zh_CN`、`zh_TW`、`ja_JP`、`ko_KR`、`de_DE`、`fr_FR`、`es_ES`、`ru_RU`，缺失时依次尝试同语言族、`en_US`、`*` 和首个文本。
- CER 使用服务端 Locale 构建共享 API 索引：支持的语言会解析到对应 locale，未知语言回退 `en_US`；服务端语言变化并重载后，已有 API 注册会重新构建索引。
- API 注册线程安全，索引会在服务器全局调度器上刷新。

## 选择配方布局

省略布局时，CER 按原料和产物的独立条目数选择默认贴图。物品的堆叠数量不影响占用格数，API 备注另有专用位置。CER 优先选择页数最少的模板，再比较总空格数。单张放不下时，原料和产物在各自区域继续翻页，备注在每页保留。

| 模板 ID | 单页原料 | 单页产物 |
| --- | ---: | ---: |
| `3x3-1x1` | 9 | 1 |
| `1x1-3x3` | 1 | 9 |
| `2x2-2x2` | 4 | 4 |
| `3x3-3x3` | 9 | 9 |
| `4x4-4x2` | 16 | 8 |
| `6x6-1x1` | 36 | 1 |
| `6x6-2x4` | 36 | 8 |

`4x4-4x2` 和 `6x6-2x4` 的成品贴图都将八个产物排为两列四行。需要指定其中一张时，注册前用 `withTemplate` 返回的配方替换原配方。

```java
ApiRecipe fixed = soup.withTemplate(DefaultRecipePage.GRID_3X3_1X1);
api.register(this, "my_plugin", List.of(fixed));
```

来源插件也可以通过 `withLayout` 提供自己的箱子图案。每行九格，`◀` 和 `▶` 分别放原料与产物，`T` 放工作站，`I` 放可选的 API 备注，`P`、`R`、`N` 放上一页、返回和下一页。`#` 留空。自定义图案带有 API 备注时，建议保留 `I`。省略 `I` 时，备注占用一个原料位置。下例自定义了两行页面，可显示三个原料和两个产物。

```java
RecipeLayout layout = RecipeLayout.patterned(List.of(
        "T◀◀◀#▶▶I#",
        "P###R###N"), "料理锅");
ApiRecipe custom = soup.withLayout(layout);
```

每条配方可以独立指定布局。指定的布局能同时容纳全部条目时优先使用。超过容量时 CER 会记录警告，并为该配方重新选择默认模板。需要自绘背景时，可以在图案的 MiniMessage 标题中引用已经注册的 CraftEngine 图像字形。
