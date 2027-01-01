---
title: 开发配方来源扩展
sidebar_label: 扩展开发
---

如果要为另一个插件编写独立适配器，让服主能按来源启用、导出和刷新配方，可以实现 `RecipeSourceProvider`。如果你维护的插件只需直接发布自己的配方，请看 [Recipe API](./api.md)。手写几条展示规则可用 [自定义配方](./custom-recipes.md)。

下面为 Paper 26.3 创建一个独立的压机扩展。CER 会显示用 9 个铁锭压制 1 个铁块的配方。扩展只提供展示数据，实际加工仍由来源插件负责。

## 1. 编写入口

准备 JDK 25，在空目录中放入一份适用于 26.3 的 CER 主插件 JAR，将这份副本命名为 `cer.jar`。本例使用 `1.2.0-alpha17` 的接口。将以下代码保存为 `PressProvider.java`。

```java
package example;

import dev.che1s.craftenginerecipe.api.*;
import dev.che1s.craftenginerecipe.api.extension.*;
import java.util.List;

public final class PressProvider implements RecipeSourceProvider {
    private static final String ID = "demo_press";

    @Override public String id() { return ID; }

    @Override public RecipeSource create(SourceContext context) {
        return new RecipeSource() {
            @Override public String id() { return ID; }
            @Override public boolean ready() { return true; }
            @Override public long revision() { return 1L; }

            @Override public List<DisplayRecipe> capture() {
                var station = new RecipeWorkstation("demo_press:press",
                        RecipeItem.of("minecraft:anvil"), "Press");
                var input = new RecipeIngredient(
                        List.of(RecipeItem.of("minecraft:iron_ingot")),
                        9, -1, RecipeIngredient.Role.INGREDIENT);
                var output = new RecipeResult(
                        RecipeItem.of("minecraft:iron_block"), 1, -1, null);
                return List.of(new DisplayRecipe("demo_press:iron_block",
                        station, RecipeLayout.defaults(), List.of(input),
                        List.of(output), List.of(), null, null));
            }
        };
    }
}
```

CER 通过公共无参构造器加载入口，再调用 `create` 创建来源。这里的数据固定，所以来源始终就绪且修订号为 `1`。原料和产物的槽位均为 `-1`，由 CER 自动排版。

## 2. 声明扩展

在同一目录创建 `MANIFEST.MF`，最后一行以换行符结尾。`CraftEngineRecipe-Provider-Class` 填写入口类的全限定名。

```text
Manifest-Version: 1.0
Implementation-Version: 1.2.0.0
CraftEngineRecipe-Provider-Class: example.PressProvider
CraftEngineRecipe-Api-Version: 1
CraftEngineRecipe-Minecraft: 26.3
```

再创建 `extension.yml`。其中的 `id` 必须和入口、来源返回的 ID 一致。`requires-cer` 表示最低核心版本，和扩展自己的版本号分开维护。

```yaml
schema: 1
id: demo_press
version: "1.2.0.0"
requires-cer: ">=1.2.0-alpha17"
names: {en_US: Press, zh_CN: 压机}
descriptions: {en_US: "Displays a press recipe.", zh_CN: "展示一条压机配方。"}
author: Example
supported-languages: [en_US, zh_CN]
integration-button:
  icons: ["minecraft:anvil"]
```

`author` 填扩展作者。`integration-button.icons` 按顺序尝试 `namespace:path` 格式的物品 ID。使用自定义图标时，建议在末尾添加一个原版物品作为备用。

## 3. 打包并验证

在上述目录中执行以下命令。只将扩展自己的类和资源打入 JAR。使用 Maven 时将 CER、Paper 和 CraftEngine 依赖设为 `provided`。

```bash
mkdir -p classes
javac -cp cer.jar -d classes PressProvider.java
jar --create --file cer-ext-demo-press_v1.2.0.0.jar \
    --manifest MANIFEST.MF -C classes . extension.yml
```

1. 将生成的 `cer-ext-demo-press_v1.2.0.0.jar` 放入测试服的 `plugins/CraftEngineRecipe/extensions/`，完整重启。
2. 以管理员身份在游戏中执行 `/cer manage integrations`，启用压机。等待首次导出完成后，用 `/cer debug sources` 检查来源状态。
3. 执行 `/cer export demo_press` 验证重新采集。检查 `plugins/CraftEngineRecipe/recipes/demo_press/` 中生成的文件，在配方浏览器中查找铁块的压机配方。

:::warning[输出目录由来源独占]
`outputDirectory()` 默认返回来源 ID。重导出会替换该目录，手写文件请放在其他目录。自定义目录时，入口和来源应返回同一个独占目录名。
:::

CER 在 `extdata/common/source-directories.yml` 中记录目录归属。请选择稳定、唯一且不含路径分隔符的目录名。停用或卸载来源后，CER 会跳过其导出文件。如需为不同工作站指定文件名，可在 `outputFileNames()` 中返回对应关系，文件名省略 `.yml`。

## 版本与加载规则

压机示例分别声明扩展版本、核心要求、API 版本和 Minecraft 版本。

| 位置 | 用途 |
| --- | --- |
| `extension.yml` 的 `version` | 标识扩展自己的版本。建议与文件名和 Manifest 的 `Implementation-Version` 一致。常用约定为 `<CER 基准版本>.<修订号>`，如 `1.2.0.0` → `1.2.0.1`。每个扩展独立递增。 |
| `requires-cer` | 指定兼容的 CER 核心版本。CER 升级后，只要接口兼容且版本满足约束，就可以沿用该扩展。 |
| `CraftEngineRecipe-Api-Version` | 当前为 `1`，须与 `RecipeSourceProvider.API_VERSION` 和入口的 `requiredApiVersion()` 一致。 |
| `CraftEngineRecipe-Minecraft` | 填逗号分隔的版本，如 `26.3,26.4.1`。`1.21` 会匹配整个 1.21 系列，`*` 跳过此项检查。 |

CER 按去掉 `_v<版本>` 的文件名分组，每组只尝试加载版本最高的 JAR。优先比较 `extension.yml` 的 `version`，缺失时读取文件名。比较时 `1.2.0` 与 `1.2.0.0` 等价。发布时每个扩展只保留一个 JAR。不同文件名也不能共用来源 ID，ID 只可使用小写字母、数字和 `_`、`.`、`-`。

`/cer reload all` 会重新扫描扩展目录。更换二进制文件后建议完整重启。核心版本不符时 CER 会在实例化入口前跳过该 JAR。若出现重复 ID、YAML 解析错误或不支持的 schema，请在启动日志和[扩展管理](./extensions.md)中查看具体原因。

## 接入真实插件

独立压机示例没有外部依赖。接入其他插件时，在 `extension.yml` 顶层加入 `dependencies`。下面是农夫乐事的实际依赖声明，换成你要读取的插件信息后再使用。

```yaml
dependencies:
  plugins:
    - name: FarmersDelight
      actual-names: [FarmersDelight]
      main-classes: [com.huidu.farmersdelight.FarmersDelightPlugin]
      version: ">=1.0.3"
      primary: true
```

- `name` 是 Bukkit 查找插件时使用的名称。`actual-names` 检查实际插件名，能区分共用 `provides` 别名的普通版与 Pro 版。可用 `main-classes` 精确匹配主类，或用 `package-prefixes` 限定包名前缀，`authors` 限定作者。
- `version` 和 `requires-cer` 均可用空格组合 `>=`、`>`、`<=`、`<`、`=`，如 `">=26.9.2 <27.0.0"`。所有条件须同时满足。
- `dependencies.plugins` 所列依赖都需要启用。只给一个依赖设置 `primary: true`，在 `create` 中通过 `context.sourcePlugin()` 获取该插件。也可以由入口实现 `requiredPluginName()` 和 `requiredPluginMainClass()`。如果两处都有声明，CER 会同时检查。构造入口时插件可能尚未就绪。

### 采集与配置

等数据完整后再让 `ready()` 返回 `true`。数据变化时更新 `revision()`，同一次采集期间保持不变。CER 在 Paper/Folia 的全局区域线程调用 `ready()`、`revision()` 和 `capture()`。让 `capture()` 同步返回完整的只读列表。稍后要回到全局线程时调用 `context.runOnGlobalThread(...)`。

通过 `SourceContext` 使用公开服务，由 CER 维护索引和菜单。避免在扩展中直接引用 `CraftEngineRecipePlugin` 等核心内部类。

| 方法 | 用途 |
| --- | --- |
| `extensionJar()`、`extensionVersion()`、`minecraftVersion()` | 查看当前扩展 JAR 路径和版本、服务端版本 |
| `extensionDataFolder()`、`loadRecipes(path)` | 获取 `extdata/<来源 ID>/`，或按 CER 支持的格式读取配方文档 |
| `sourceOption(ID, "gui.theme", "standard")` | 读取 `integration.yml` 的嵌套选项。最后一个参数是布尔值或字符串形式的默认值 |
| `craftEngineDataReady()`、`craftEngineDataGeneration()` | 检查 CraftEngine 数据快照是否就绪、是否更新 |
| `itemDisplayName()`、`localizedItemNames(id)`、`resourcePackTranslation()` | 获取物品显示名、各语言名称或资源包译文 |

在 `extension.yml` 的 `integration-defaults` 中声明初始值。`mode` 支持 `ask`、`enabled` 和 `disabled`，优先于入口的 `defaultMode()`。其他选项可嵌套，值仅支持布尔值和字符串。CER 只补齐 [`integration.yml`](./extensions.md) 中缺失的选项。

```yaml
integration-defaults:
  mode: ask
  export-missing: true
  reexport-on-reload: true
  reexport-craftengine-on-ce-reload: false
  gui:
    theme: standard
```

自动导出时机见[配方导出与刷新](./recipe-data.md)。示例中的 `gui.theme` 是自定义选项，须由扩展读取并处理。

## 在 JAR 中附带语言、资源和导航

需要这些功能时，在前面的 `extension.yml` 顶层添加以下字段。把实际使用的文件加入打包命令，保持相对于 JAR 根目录的路径。

```yaml
language-source: demo_press
resource-packs: [cer_demo_press]
```

```text
cer-ext-demo-press_v1.2.0.0.jar
├── META-INF/MANIFEST.MF
├── example/PressProvider.class
├── example/PressProvider$1.class
├── extension.yml
├── workstation-presets.yml
├── category-presets.yml
├── lang/
│   ├── en_US.yml
│   └── zh_CN.yml
└── resourcepack/cer_demo_press/
    ├── pack.yml
    ├── configuration/
    └── resourcepack/assets/
```

### 多语言文本

在 `names` 和 `descriptions` 中为 `supported-languages` 列出的每种语言填写名称和说明。CER 的界面语言包括 `en_US`、`zh_CN`、`zh_TW`、`ja_JP`、`ko_KR`、`de_DE`、`fr_FR`、`es_ES` 和 `ru_RU`。

将 `language-source` 设为来源 ID，按语言提供 `lang/<locale>.yml`。CER 会在 `extdata/demo_press/lang/` 生成可编辑副本，升级时补齐新键并保留本地修改。例如，在 `en_US.yml` 中写 `station.press: "Press"`，在 `zh_CN.yml` 中写 `station.press: "压机"`。将示例中工作站的第三个参数 `"Press"` 换成 `context.text(ID).deferred("station.press", "Press")`，即可在玩家查看时选择译文。

`context.text(ID)` 返回 `SourceText`。`text(...)` 立即格式化，`deferred(...)` 延迟解析已有的语言键。查找顺序为当前语言、该来源的 `en_US`、调用时的备用文本。命名参数成对传入，如 `text("cost", "Cost: {amount}", "amount", 9)`。

CraftEngine 物品名优先用 `ItemDefinition.translationKey()` 查找资源包和 `configuration/lang/<locale>.yml` 中的译文。缺少译文时，CER 还会尝试 `CustomNameProcessor` 和 `ItemNameProcessor`。

### 资源包

`resource-packs` 中的每个 ID 对应 `resourcepack/<ID>/`，其中须有 `pack.yml`。建议为每个包分配独立且稳定的 ID，避免破坏配方和菜单已有的引用。只有内容相同且非空的包才能共用 ID。

CER 将文件提取至 `plugins/CraftEngineRecipe/resources/<ID>/`，再合并到 CraftEngine 的资源包。`.cer-resource-state.yml` 记录版本和文件哈希。更新时补齐缺失的文件，只替换或删除仍与上一次随附版本一致的文件。重新生成并向玩家分发 CraftEngine 资源包后，客户端才能看到新贴图。

### 工作站预设

在 `workstation-presets.yml` 中使用 `schema: 2`。下面把压机加入“机器”目录，并让动态生成的 `demo_press:` 工作站沿用同一目录和标题样式。

```yaml
schema: 2
folder:
  id: machines
  icons: [demo_press:press, minecraft:anvil]
  name: {en_US: Machines, zh_CN: 机器}
  lore:
    en_US: ["Browse machines"]
    zh_CN: ["浏览机器配方"]
navigation:
  - id: "demo_press:press"
presentation:
  station-prefixes: ["demo_press:"]
  styles:
    default: {remove-spaces: false, bold: false}
    en_US: {remove-spaces: true, bold: false}
    zh_CN: {bold: true}
```

- 多个扩展共用 `folder.id` 时，CER 合并各自的 `folder.icons`，依次尝试候选图标。目录的名称和说明各取加载顺序中首个非空定义，优先使用玩家语言，再尝试英语或可用的备用文本。[工作站导航](./workstations.md)里手填的 `icon`、`name` 和 `lore` 优先。
- CER 按 `navigation` 的顺序补入缺少的工作站，保留已有顺序。判断归属时显式 ID 优先，动态工作站按最长匹配前缀归属。标题样式按最长前缀匹配，依次查找指定地区、同语言和 `default`。省略预设文件时，扩展不认领动态工作站，标题默认保留空格且不加粗。

### 分类预设与归属

如果配套的 CraftEngine 内容包注册了 `demo_press` 命名空间，可在 `category-presets.yml` 提供默认分类。`authors` 填内容包 `pack.yml` 中的作者。

```yaml
schema: 1
presets:
  - id: demo_press
    authors: [Example]
    visibility: player
    hidden-categories: ["demo_press:gui"]
```

管理员可在 `extdata/demo_press/integration.yml` 的 `presets` 下覆盖同 ID 的定义。只填写 `id` 和 `mode` 时会沿用 JAR 中的定义。生效条件和可见性见[扩展管理](./extensions.md)与[分类管理](./categories.md)。

CER 在 `navigation/categories.yml` 与 `navigation/workstations.yml` 的受管条目中写入 `cer-managed-by: cer-ext-demo-press.jar`。标记省略版本号，更新扩展时保持稳定。已有条目与启用的预设匹配时也可能补上标记，保留其他字段。扩展被停用、移除或加载失败后，CER 会清理其受管条目，保留无标记的本地条目和自定义按钮。

## 从源码构建项目扩展

每个扩展在 `extensions-build/<模块>/` 下维护自己的 `pom.xml`、`src/main/java/`、`src/main/resources/` 和测试。例如，原版耕地数据随 `minecraft-cultivation` 模块的 `src/main/resources/cultivation/vanilla.json` 打包，原版配方由 CraftEngine 在运行时提供。

使用 JDK 25 和 Maven，在仓库根目录安装核心到本地 Maven 仓库，再构建目标模块。

```bash
mvn install
mvn -f extensions-build/pom.xml -pl farmersdelight clean package
```

生成的 JAR 位于 `extensions-build/farmersdelight/target/`。去掉 `-pl farmersdelight` 可构建全部可用模块。发布修订版时，同步修改子模块 `pom.xml` 的 `<version>` 和 `extension.yml` 的 `version`。文件名与 Manifest 从 `project.version` 生成，无需修改共享父 POM 的版本。

- 运行 `mvn -Dtest=LanguageBundleCoverageTest test` 核对测试所列模块的语言键及占位符。新增模块时一并补充测试列表。`scripts/generate-language-files.py` 使用在线翻译并保护 MiniMessage 标签、参数、颜色代码与首尾空格。脚本含旧目录清单，使用前先核对输入路径并复核译文。
- 完整构建需要 Python 3。在 `JAVA_HOME` 指向 JDK 25 时运行 `./build-all.sh`。macOS 上若使用 `/opt/homebrew/opt/openjdk@25`，也可运行 `./build.sh`。用 `CER_MAVEN` 指定 Maven 可执行文件。`./build-all.sh --list-extensions` 可列出本次会构建的模块。
- 脚本会更新 `dist/` 中的核心 JAR 和 `dist/extensions/` 中的扩展 JAR。核心分为 `1.21-1.21.11`、`26.1`、`26.2`、`26.3`、`26.4.1` 五个构建目标。每份核心 JAR 中的 `META-INF/cer-embedded-extensions/` 包含 `craftengine`、`craftengine-cultivation`、`minecraft-cultivation`。首次释放规则见[扩展安装与管理](./extensions.md)。
