---
title: Recipe API
sidebar_label: Recipe API
---

[WoodworkingSaw](https://github.com/che11111/WoodworkingSaw) 将 `transformations.yml` 中的规则发布为 CER 的锯木台配方页面。实际合成仍由 WoodworkingSaw 处理。

如果插件已经整理好展示数据，可以通过 API 直接发布。要让服主在 CER 中启用来源、导出或刷新其他插件的配方，请[开发配方来源扩展](./extension-development.md)。手写展示页面可用 [YAML 自定义配方](./custom-recipes.md)。

## 声明依赖

使用与服务端相同版本的 CER JAR 编译。在插件的 `plugin.yml` 中选择一种依赖方式。WoodworkingSaw 可以独立运行，因此使用可选依赖。

```yaml
softdepend: [CraftEngineRecipe]
```

如果插件必须依赖 CER 才能运行，使用必需依赖。

```yaml
depend: [CraftEngineRecipe]
```

## 发布锯木台配方

以「1 块橡木木板转化为 1 个橡木楼梯」为例。将下方代码保存为 `SawRecipePublisher.java`，并调整包名。在插件主类中，等转化规则加载完成后调用 `SawRecipePublisher.publish(this)`，把返回值保存在字段 `registration` 中。接入自己的插件时，请换用自己的来源命名空间和工作站。

如果 CER 是可选依赖，请先检查 `Bukkit.getPluginManager().isPluginEnabled("CraftEngineRecipe")`，确认启用后再加载引用 CER API 的类。WoodworkingSaw 的[完整实现](https://github.com/che11111/WoodworkingSaw/blob/main/src/main/java/dev/che1s/woodworkingsaw/CerRecipePublisher.java)通过反射调用 API。

```java
package example;

import dev.che1s.craftenginerecipe.api.ApiItem;
import dev.che1s.craftenginerecipe.api.ApiNote;
import dev.che1s.craftenginerecipe.api.ApiRecipe;
import dev.che1s.craftenginerecipe.api.CerRecipeApi;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;

public final class SawRecipePublisher {
    public static CerRecipeApi.Registration publish(Plugin owner) {
        CerRecipeApi api = Bukkit.getServicesManager().load(CerRecipeApi.class);
        if (api == null) {
            owner.getLogger().warning("CraftEngineRecipe API is unavailable");
            return null;
        }

        LocalizedText sawTable = LocalizedText.of(Map.of(
                "zh_CN", "<gold>锯木台</gold>",
                "en_US", "<gold>Saw Table</gold>"));
        ApiNote note = new ApiNote(
                LocalizedText.of(Map.of("zh_CN", "锯木台转化", "en_US", "Saw Table conversion")),
                List.of(LocalizedText.of(Map.of(
                        "zh_CN", "<gray>手持橡木木板右键锯木台</gray>",
                        "en_US", "<gray>Right-click the saw table with oak planks.</gray>"))));

        ApiRecipe rule = new ApiRecipe(
                "transform/minecraft/oak_planks",
                new ApiItem("woodworkingsaw:saw_table", sawTable),
                List.of(new ApiItem("minecraft:oak_planks")),
                List.of(new ApiItem("minecraft:oak_stairs")),
                note
        );
        return api.register(owner, "woodworkingsaw", List.of(rule));
    }
}
```

### 配方与物品 ID

- `register` 的第二个参数是来源命名空间，只允许小写英文字母、数字、`_`、`.` 和 `-`。每条 `ApiRecipe` 的第一个参数是来源内稳定且唯一的配方 ID，额外允许 `/`。上例的完整配方地址为 `cer-recipe:woodworkingsaw/transform/minecraft/oak_planks`。
- 每条配方需要一个工作站、至少一个产物，可有任意数量的原料和最多一条 `ApiNote` 备注。`ApiItem` 的第四个参数是展示数量，最小为 1，默认也是 1。例如，`new ApiItem("minecraft:magma_cream", null, List.of(), 2)` 表示 2 个岩浆膏。
- 工作站图标、原料和产物都能使用原版或 CraftEngine 的 `namespace:path`，也可以传入[完整物品地址](./addresses.md#item-id)，例如 `cer-item:minecraft/minecraft:oak_planks`。物品别名 `item-aliases` 会应用于这些物品和背包查询。

第三方物品要保留来源和大小写。例如，用 `new ApiItem("cer-item:slimefun/ENHANCED_CRAFTING_TABLE")` 作为工作站图标时，原 ID 不符合 `namespace:path` 格式，CER 会将来源和原 ID 编码成可逆的工作站目录键。调用 API 时直接传入物品地址即可。

### 多语言名称和备注

物品名称、描述（Lore）、工作站名称和备注都支持 MiniMessage。`ApiNote` 的第一个参数是标题，第二个参数是逐行显示的描述。每行可以提供独立的 `LocalizedText`。

CER 内置 `en_US`、`zh_CN`、`zh_TW`、`ja_JP`、`ko_KR`、`de_DE`、`fr_FR`、`es_ES` 和 `ru_RU`。`LocalizedText.resolve` 先找完全匹配的译文，再按顺序尝试同语言的其他译文、`en_US`、`en`、`*`，最后使用第一个非空文本。在锯木台示例中，选择繁体中文的玩家会看到简体中文，选择日语的玩家会看到英文。

CER 用服务端 Java 的默认语言构建共享索引，无法匹配时使用 `en_US`。索引会保留各语言译文，玩家切换界面语言时无需重新注册配方。服务端语言改变后，执行 `/cer reload all` 可用新语言重建已注册配方的索引。

### 为单条配方指定布局

CER 根据原料和产物的条目数自动选择[配方布局](./layouts.md)。一组物品占一格，备注在默认模板中有专用位置。`4x4-4x2` 和 `6x6-2x4` 的 8 个产物槽都排成两列四行。

要固定模板或自定义图案，将 `rule.withTemplate(...)` 或 `rule.withLayout(...)` 返回的新配方传给 `register`。自定义背景可在图案的 MiniMessage 标题中引用已注册的 CraftEngine 图像字形。指定的布局放不下全部条目时，CER 会记录警告并为这条配方重新选择默认模板。

## 更新和注销

每个来源命名空间由一个 Bukkit 插件独占。如果上例返回 `null`，说明服务尚不可用，请在服务就绪后重新发布。每次重载 `transformations.yml` 时，用已保存的注册句柄调用 `registration.replace(recipes)` 发布该来源的**全部配方**。如果再次用同一命名空间调用 `register`，之前的注册句柄会失效。

插件停用时 CER 自动移除该插件发布的配方。提前停止展示时，可以调用 `registration.unregister()` 或 `registration.close()`。注册操作线程安全。CER 通过全局调度器安排索引刷新，`register` 返回时索引可能仍在更新。

## 管理员通知

`config.yml` 中的 `indexing.notify-admins-on-api-register` 默认为 `true`。首次注册、配方数量变化或注销时，CER 会通知在线管理员。仅更新名称或描述且配方数量不变时不会重复通知。离线管理员不会收到补发通知。通过 API 注册的来源无需在 `/cer manage integrations` 中确认。

例如，WoodworkingSaw 一次注册 24 条配方时，拥有 `craftenginerecipe.admin` 权限的在线玩家会看到以下消息。

```text
[CER] 检测到通过 API 接入的配方来源：WoodworkingSaw
命名空间：woodworkingsaw
已接入 24 条配方，索引构建完成。
```

## 监听 CER 重载

命令或管理页面触发的重载成功完成后，CER 在全局调度器上发出 Bukkit 事件 `dev.che1s.craftenginerecipe.api.event.CerReloadCompleteEvent`。监听器可以通过 `event.getScope()` 区分全部重载（`ALL`）、配置重载（`CONFIG`）和配方重载（`RECIPE`）。需要最新索引的插件可在此时读取配方目录，再将文件写入交给异步任务。
