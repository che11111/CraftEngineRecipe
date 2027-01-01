---
title: 菜单样式与自定义
sidebar_label: 菜单自定义
---

## 选择和预览样式

CER 默认启用五个内置样式包，分别为 `cer_menu_cute`、`cer_menu_rough`、`cer_menu_wood`、`cer_menu_vanilla`、`cer_menu_map`。可以在[界面图库](../gallery-zh.md)比较样式，或执行 `/cer open wood` 临时使用木板样式。

管理员在游戏中执行 `/cer manage menu-packs` 查看已安装的样式包。带附魔光效的样式已经启用。右键打开空白预览，目录区保留返回按钮。左键切换启用状态，至少要保留一个样式。若在这里停用默认样式，CER 会选择剩余列表中的第一个作为默认样式。

**在管理页面切换后**，CER 会准备资源文件。全部调整完成后，手动执行一次 `/ce reload all`。

## 用指令管理样式包

以下指令也可在控制台执行。样式包可填完整名 `cer_menu_wood` 或简写 `wood`。子指令 `menu-packs` 也可写成 `menupacks`。

| 指令 | 效果 |
| --- | --- |
| `/cer manage menu-packs enable wood` | 启用木板样式 |
| `/cer manage menu-packs enable all` | 启用所有已发现的样式 |
| `/cer manage menu-packs default wood` | 将木板样式设为服务器默认样式，同时启用它 |
| `/cer manage menu-packs disable rough` | 停用粗版样式。若它是当前默认样式，请先指定另一个默认样式 |

**通过指令修改后**，CER 在安装成功后执行 `config.yml` 中的 `menu-packs.reload-command`（默认 `ce reload all`），随后重载 CER。该项留空时只重载 CER。连续修改时请等待上一次安装完成。

## 玩家个性化

当 `personalization.enabled` 开启时，右键主菜单的工作台按钮可选择样式、默认页面、界面语言和是否恢复上次浏览位置，也可恢复默认偏好。支持的界面语言有 `en_US`、`zh_CN`、`zh_TW`、`ja_JP`、`ko_KR`、`de_DE`、`fr_FR`、`es_ES`、`ru_RU`。

- `personalization.menu-packs` 限定玩家可选的已启用样式。如果没有任何匹配项，CER 会列出全部已启用样式。
- 尚未保存个人样式时，优先使用可选的 `personalization.default-menu-pack`，再尝试 `menu-packs.default`。要给新玩家统一指定样式，请同时检查这两项。
- 启用位置记忆后，按 Esc 退出保存的位置默认保留 3 分钟，可用 `browser.remember-last-page-minutes` 调整。
- 全局 `hotkey.enabled` 默认关闭。管理员开启后，玩家的 `Shift+F` 选项默认打开，可以自行关闭。详见[指令与操作](./commands.md)。

## CER 配方书

玩家可执行 `/cer getbook` 获取纸载体的 CER 配方书，管理员可用 `/cer givebook <玩家名>` 给予在线玩家。主手拿着配方书时，默认手势如下。

| 默认手势 | 副手空手 | 副手有物品 |
| --- | --- | --- |
| 左键 | 打开物品分类 | 查询副手物品配方 |
| 右键 | 打开合成器分类 | 查询副手物品参与合成 |
| 潜行左键 | 打开搜索 | 打开搜索 |
| 潜行右键 | 查询准星方块配方 | 查询准星方块配方 |

“查询准星方块参与合成”和“打开个性化设置”默认未绑定。玩家可在个性化页面为任意手势选择这两个动作，也可点击“恢复默认偏好”。

管理员可在 `/cer manage` → **插件设置** → **配方书设置** 中启用或关闭配方书和可选的 CraftEngine 合成配方，并编辑当前界面语言的名称与 Lore。默认合成配方需要 4 个金粒、2 张纸、1 本书、1 个工作台和 1 个指南针。

```text
金粒    工作台  金粒
纸      书      纸
金粒    指南针  金粒
```

## 自定义按钮

管理页可右键编辑已有按钮。要手动新增按钮，把 `display` 和 `actions` 条目插入 `navigation/categories.yml` 或 `navigation/workstations.yml` 的 `tree` 或某个目录的 `children` 中。按钮不填 `id`。下面的指南针只对管理员显示，点击后会关闭当前页面，再以玩家身份打开管理页。

```yaml
tree:
  - display:
      material: minecraft:compass
      name:
        zh_CN: 打开管理页
        en_US: Open Management
    visibility: admin
    hide-inaccessible: true
    actions:
      all:
        - 'sound: UI_BUTTON_CLICK-1-2'
        - close
        - 'delay: 2t'
        - 'command: cer manage'
```

`actions` 可按 `left`、`right`、`shift_left`、`shift_right` 和 `middle` 分别配置，未指定的点击类型回退到 `all`。指令省略开头的 `/`。用 `command:` 或 `player:` 以玩家身份执行，用 `console:` 以控制台身份执行。Folia 遇到 `op:` 会停止执行后续动作。

保存后，分类按钮使用 `/cer reload all`，工作站按钮使用 `/cer reload config`。更多示例见 `plugins/CraftEngineRecipe/example/navigation/categories-example.yml`。

## 布局、音效和资源

编辑 `plugins/CraftEngineRecipe/resources/<样式包>/menu/` 中的页面文件。以可爱版为例，`browse.yml` 管理物品分类和工作站，`utility.yml` 用于管理页、未应用列表和可制作视图。具体对应关系以各文件的 `pages` 为准。

在页面文件的 `sounds` 中可以直接写声音名，也可以写成 `声音名-音量-音调`。空字符串关闭对应音效。

```yaml
sounds:
  click: minecraft:ui.button.click
  open-menu: 'BLOCK_IRON_DOOR_OPEN-1-2'
  close-menu: ''
```

仅改布局或音效时执行 `/cer reload config`。如果还改了材质、模型或字体资源，等 CER 发布完毕后再执行 `/ce reload all` 并更新客户端资源包。

CER 使用本地样式包内的 `.cer-resource-state.yml` 记录内置文件的哈希值，更新时会补齐缺失文件，更新或清理未改动的旧文件，保留本地修改。请保留该状态文件。`plugins/CraftEngine/resources/CraftEngineRecipe/subpacks/` 是每次发布时重新生成的副本，直接修改这里的文件会丢失。
