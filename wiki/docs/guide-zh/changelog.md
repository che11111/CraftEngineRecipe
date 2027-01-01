---
title: 更新日志
sidebar_label: 更新日志
---

## 1.2.0-alpha17 开发分支

以下按功能汇总自 alpha5 以来的变化。各扩展独立更新，已发布版本及附件请查看 [Releases](https://github.com/che11111/CraftEngineRecipe/releases)。

- 增加 [CER Web](./web.md) 网页配方浏览器，支持公开范围设置、合成链、配方展览、图片导出和静态部署。
- [来源扩展](./extensions.md) 使用各自的 `extdata/<来源 ID>/integration.yml`。新增钓鱼、村民交易、自然生成、机器与商店等数据，详见[适配表](./integrations.md)。
- [分类](./categories.md)与[工作站](./workstations.md)使用 `tree` 保存目录层级。管理菜单包请用 `/cer manage menu-packs`。
- 增加 `/cer itemid` 与 `/cer openrecipe`，可复制[物品地址](./addresses.md)并为玩家打开配方。
- [自定义配方](./custom-recipes.md)和 [Recipe API](./api.md) 支持七种自动布局模板。来源导出可以将数据、布局和翻译拆分保存。
- 新增 Minecraft 26.4.1 构建，详见[环境要求](./requirements.md)。升级前先阅读[备份和迁移步骤](./updating.md)。

下面保留历史版本记录。旧指令和旧配置仅供查阅，当前用法见[指令与操作](./commands.md)。

## 1.2.0-alpha5

- 指令重构为 `/cer reload all|config|recipe`，并新增分类、工作站、适配和菜单管理子指令。
- 游戏内配置编辑器会根据实际修改内容，仅重载插件配置或额外刷新配方索引，避免普通设置触发完整重载。
- 管理页新增 `menu-packs`：支持启用状态光效、左键开关、右键空白样式预览，并在切换后提示管理员手动执行 `/ce reload all`。
- 新增 `/cer debug status|sources|integrity|report`，并补充最近 1/5 分钟 P50/P95/P99、重载阶段耗时和来源健康信息。
- 适配管理页的每个来源 Lore 会显示完整扩展 JAR 文件名及版本。

## 1.2.0-alpha4

- 新增 CER 配方书物品与独立的 `cer_recipe_book` CraftEngine 子包。
- 新增 `/cer getbook` 与 `/cer givebook <玩家名>`；配方书手势可执行玩家配置的配方查询、用途查询、搜索、准星查询和个性化动作。
- 玩家偏好页面支持分别绑定配方书手势，并新增“恢复默认偏好”按钮；“准星方块参与合成”和“打开个性化”默认不绑定。
- 管理员可启用/禁用配方书及可选的 CraftEngine 合成配方，并编辑九语言名称与 Lore。
- 界面扩展到 9 种玩家可选语言，包括西班牙语（`es_ES`）；菜单、Dialog、消息、合成器和可解析的物品名称跟随玩家语言。
- CraftEngine、CraftEngine 耕地和原版耕地来源改为带版本号的扩展；首次运行释放到 `extensions/`，`/cer reload all` 会重新扫描扩展 JAR 变更。
- 原版耕地数据直接随扩展发布；原版配方与九语言名称由 CraftEngine 来源提供。
- 增加扩展版本依赖校验、同名扩展最高版本选择、扩展独立资源包和本地化扩展元数据。
- 管理页面重组为“数据与性能”“通用设置”“配方书设置”。
- 新增独立的 `cer-ext-farmersdelightpro` 来源，拥有自己的 Provider ID、资源包、配方目录、插件指纹，并支持 Pro 专用烹饪锅组导入。

## 1.1.0

- 新增 `/cer manage`，可在游戏内管理分类、隐藏规则、排序、合成器和按钮。
- 新增 `/cer manage integrations`，支持农夫乐事、森罗物语与 CustomCrops 的配方和栽培导入。
- 新增统一的 `recipes/` 配方索引、YAML 自动重载和自定义展示配方。
- 新增 CER Recipe API，其他插件可发布配方展示。
- 新增多套菜单样式、玩家个性化、浏览位置恢复和菜单样式管理。
- 新增背包可制作搜索、栽培页面，扩展合成器浏览。
- 新增 `/cer export` 与 `/cer debug recipes|performance`。
- YAML 配方扫描和解析改为异步，未修改文件复用缓存；全局线程负责 Bukkit 转换与最终发布。

## 1.0.17

- 增加 GitHub 正式版更新提醒，默认开启，可通过 `check-for-updates` 关闭。
- 增加合成器分类页，可按工作台、熔炉、高炉、烟熏炉、营火、切石机、锻造台和酿造台浏览配方。
- 增加主手查询、准星方块查询和操作说明按钮；准星查询可使用 `/cer target`。
- 支持 `/cer hand`、`/cer target` 查询原版及 CraftEngine 物品的制作配方。


## 1.0.16

- 主手与准星查询分别播放成功或失败声，不叠加普通点击、打开或关闭声。
- 分类栏或物品列表翻到边界、左键或右键物品没有可打开的配方时，复用 `sounds.query-failure`，每次只播放一次失败声。
- 修复 `UI_BUTTON_CLICK-1-2` 等带音量、音调参数的声音写法；统一使用 `sounds.open-menu`、`sounds.close-menu` 设置开关菜单声音。
- 修复翻页时叠加播放多个声音的问题，分类切换、物品翻页与返回可分别设置音效。
- 合成器分类页沿用分类栏布局，支持分页，并遵循权限与隐藏规则。
- 更新按钮图标、默认标题样式和配色，同步中英文文案。
- 旧 `config.yml` 和内置中英文语言文件自动补齐缺失配置，保留已有设置。
- 资源包语言读取与搜索索引构建改为后台处理，物品名称分批读取，减少加载时的集中处理。
- 支持按物品 ID、名称、翻译键、中文拼音和首字母搜索；读取资源包语言文件，补全翻译名称搜索。

## 1.0.14

- 增加 Folia 实验性支持，Folia 下禁用临时 OP 按钮动作。

## 1.0.8

- 分类支持自定义顺序、可见权限和隐藏规则；`hidden-items` 可用 `'*'` 隐藏分类内全部直接物品，`hidden-categories` 可连同分类按钮一起隐藏。
- 增加自定义按钮，支持声音、关闭菜单、延迟、玩家命令和控制台命令等动作。
- 增加中英文语言文件，可修改标题、按钮、悬浮说明与提示消息。
- 内置背景和按钮资源，首次启动自动安装到 CraftEngine；保留安装标记后，不会因资源目录改名而重复安装。本地副本只补缺，不覆盖已有文件。
