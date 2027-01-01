---
title: CER Web 配置与公开范围
sidebar_label: 配置与公开范围
---

修改 `plugins/CraftEngineRecipe/extdata/cer_web_plugin/config.yml`，保存后执行 `/cerweb export`。下列片段分别对应同一个文件中的不同设置。修改已有键即可，避免重复定义。

## 控制网站上能查到的配方

默认情况下，CERWeb 按普通非 OP 玩家的权限筛选内容。以下两项都为空时，仍会导出符合条件的公开配方。

```yaml
public-namespaces: []
public-permissions: []
```

例如，已经应用了 `customcrops` 命名空间，游戏内仅管理员可见，希望网页访客也能浏览它。同时需要在网页展示受 `slimefun.command.guide` 权限限制的配方，可以改为下面的配置。

```yaml
public-namespaces: [customcrops]
public-permissions: [slimefun.command.guide]
```

- `public-namespaces` 额外开放已应用的命名空间。未应用的命名空间要先在[分类管理](./categories.md)中应用。隐藏分类和物品的规则仍会生效。
- `public-permissions` 给导出过程添加权限节点。将命名空间公开后，配方单独要求的权限仍需满足。带有玩家专属可见性回调的 API 配方仅在游戏内展示。
- 如果产物或工作站图标不可见，或一项必要原料的所有候选都被过滤，整条配方会被排除。

:::warning[公开前检查导出结果]
静态网页没有游戏账号权限检查。所有能访问该站点的人都可以读取导出的数据和图片。先核对受限物品、交易坐标和价格等内容。收紧权限后，重新导出并替换对外发布的旧站点。
:::

CERWeb 通过 `recipeIndex().publicCatalog(...)` 读取同一份游戏配方索引，手写的标准配方也参与筛选。工作站沿用 `navigation/workstations.yml` 的顺序和游戏内的文件夹结构。移动工作站或目录后，开启自动导出的网站会同步更新。

## 控制导出时机

```yaml
auto-export: true
reload-on-cer-reload: true
export-work-budget-millis: 3
```

- `auto-export` 在首次索引就绪及目录发生变化时触发导出。
- `reload-on-cer-reload` 在 CER 成功执行 `all`、`config` 或 `recipe` 重载后重新读取网页配置并导出，管理界面触发的重载也适用。只想手动更新时将两个开关都设为 `false`。
- `export-work-budget-millis` 是每轮在全局线程采集目录的毫秒预算。采集完成后，后台线程根据固定的目录快照扫描资源、生成搜索索引和物品数据分片、写入网站并准备 FTP 发布清单。大型服务器可先保留默认值，观察导出期间的 MSPT。

## 补齐原版材质、音效与物品图标

```yaml
accept-download: false
minecraft-client: ''
minecraft-launcher: ''
resource-packs: []
download-head-skins: false
```

1. 缺少原版图标时，将 `minecraft-client` 指向与服务端版本匹配的 Java 版客户端 JAR。也可留空并开启 `accept-download`。CERWeb 会从 Mojang 版本清单查找客户端，下载后校验大小和 SHA-1，缓存到 `cache/<版本>.jar`。该开关也允许下载所需音效。离线时可从资源包、本机缓存和启动器读取音效。将 `minecraft-launcher` 指向包含 `versions/` 和 `assets/` 的游戏目录，留空使用系统默认位置。
2. CERWeb 读取 CraftEngine 已启用的源资源包，即使发给玩家的 ZIP 已加密也能使用服务端原始资源。CraftEngine 配置中 `resource-pack` 下的 `merge-external-folders` 和 `merge-external-zip-files` 相对于 `plugins/` 解析。额外资源可在 CERWeb 的 `resource-packs` 中列出含 `assets/` 的未加密目录或 ZIP，靠后的优先。CERWeb 配置中的相对路径以本配置所在目录为起点。
3. 玩家头颅贴图可以手动放到 `skins/<贴图哈希>.png`，或开启 `download-head-skins` 下载配方用到的贴图。重新导出后检查 `site/data/missing-assets.txt`。

### 网页与游戏画面不一致时

- 普通箱子沿用游戏内分页和槽位规划，工作台、熔炉、锻造台、切石机和酿造台等使用各自的容器坐标。自定义背景错位时，检查 CraftEngine 位图的尺寸、上升值（`ascent`）和标题偏移。
- 物品图标支持平面贴图、方块模型、物品模型选择和 `CustomModelData`。三维模型按 256 × 256 像素投影，平面物品使用资源包的贴图尺寸。支持的动画贴图会按 `.mcmeta` 的帧设置导出为 APNG。专用实体渲染、着色器或其他插件的动态显示可能与游戏内不同。

## 可选的游戏字体

如需在物品名称、说明、配方标题和堆叠数量中使用游戏字体，先用启动器运行一次目标版本。脚本会读取客户端位图字库和启动器下载的 GNU Unifont，生成内嵌 WOFF2 的 CSS。下面以 26.3 为例，在 CER 源码仓库根目录执行。将 `GAME_DIR` 设为本机包含 `versions/` 和 `assets/` 的游戏目录。

```sh
GAME_DIR='/path/to/minecraft'
python3 -m venv .venv-cer-fonts
.venv-cer-fonts/bin/python -m pip install Pillow 'fonttools[woff]'
.venv-cer-fonts/bin/python scripts/build-web-fonts.py --minecraft-dir "$GAME_DIR" --version 26.3 --output ./cer-web-fonts
```

把生成的 `fonts.css`、`FONT-SOURCES.txt` 和 `FONT-LICENSE.txt` 一起放进服务端的 `plugins/CraftEngineRecipe/extdata/cer_web_plugin/fonts/`，执行 `/cerweb export`。导出器将这三个文件复制到 `site/assets/fonts/`，离线打开也能加载字体。两个文本文件分别记录字体来源和授权信息。

## 网站名称、图标与页脚

```yaml
website:
  server-name: '示例生存服'
  logo: ''
  favicon: ''
  footer-copyright: ''
```

`server-name` 显示在页首和浏览器标签页。`logo` 和 `favicon` 可填写 `branding/logo.png` 这样的实际文件路径，支持 PNG、JPEG 和 WebP，网站图标还支持 ICO。留空使用内置图标。

`footer-copyright` 留空使用随网页语言切换的默认页脚。填入文字后，各语言都显示同一段文字。需要按语言修改时，编辑 `lang/<语言>/ui.json` 中的 `copyright`。保留其他文案中的占位符，缺失的键会使用内置翻译。

## 修改网页语言文件

九种语言各有一份 `lang/<语言>/ui.json`，词条按 `navigation`、`settings`、`browser` 等功能分组。例如，修改简体中文折叠提示时，编辑 `lang/zh_CN/ui.json` 中 `settings` 下的 `foldHint`，保留 `{from}`、`{to}` 和 `{height}`，网页会自动填入裁切范围和高度。

保存后执行 `/cerweb export`。每种语言会在 `site/lang/<语言>/` 下生成三个可离线加载的文件。直接编辑生成文件的改动会在下次导出时丢失。

| 文件 | 内容 |
| --- | --- |
| `ui.js` | 页首、设置、配方展览、合成链和画布的界面文案 |
| `items.js` | 物品名称和说明（Lore），同一物品的不同展示形式按目录索引保存 |
| `recipes.js` | 配方标题与说明、工作站和工作站目录名称 |

下一步可选[离线浏览、内置 HTTP、静态托管或自动发布](./web-deployment.md)。
