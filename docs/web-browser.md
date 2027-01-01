# 网页配方浏览器

将 CERWeb 的 JAR 放入服务端 `plugins/`，与 CraftEngineRecipe、CraftEngine 一起启动。Paper/Folia 加载 CERWeb 后，网站会在 CER 索引就绪时生成。拥有 `craftenginerecipe.admin` 的玩家和控制台可以执行 `/cerweb export`，重新读取配置并开始导出。索引正在更新时，请求会排队。

如果把 CERWeb 放进 `plugins/CraftEngineRecipe/extensions/`，本版 CER 会在启动或重载时识别它。首次安装时会把 JAR 移入 `plugins/`。升级已安装的 CERWeb 时，新版 JAR 会进入 Paper 配置的插件更新目录（默认 `plugins/update/`）。移动完成后，完整重启一次服务器即可加载。相同内容的副本会自动清理，同一版本号对应不同文件时，控制台会列出冲突文件。

配置和网站位于 `plugins/CraftEngineRecipe/extdata/cer_web_plugin/`。打开 `site/index.html` 即可离线浏览。导出器按源码 `src/main/resources/site/` 的相对路径复制页面、样式和脚本。部署到静态主机时，请一并上传下列目录。

| 目录 | 内容 |
| --- | --- |
| `css/` | 页面、配方浏览器和关系图样式 |
| `js/shared/`、`js/browser/` | 共享设置、语言和音效，以及物品、工作站和配方浏览 |
| `js/chains/`、`js/exhibition/` | 合成链、关系图和配方展览 |
| `data/` | 配方目录及离线图标数据 |
| `lang/<语言>/` | 该语言的网页界面、物品文本、配方文本 |
| `assets/` | 站点标志、字体与音效 |
| `textures/` | 物品和配方界面的 PNG 贴图 |

```yaml
accept-download: false
minecraft-client: ''
minecraft-launcher: ''
resource-packs: []
download-head-skins: false
auto-export: true
export-work-budget-millis: 3
reload-on-cer-reload: true
public-permissions: []
public-namespaces: []
```

- 将 `accept-download` 改为 `true`，并执行 `/cerweb export`。插件从 Mojang 的版本清单查找与服务端相同版本的 Java 版客户端，按清单校验大小及 SHA-1，然后缓存文件。离线服务器可将 `minecraft-client` 设为已有客户端 JAR 的绝对路径，也可使用相对于该扩展目录的路径。
- 插件读取 CraftEngine 已启用的服务端资源包源目录及其 `merge-external-folders`、`merge-external-zip-files`。客户端分发包开启保护时，导出器仍使用服务器持有的原始资源。若资源由单独的构建流水线生成，或只有独立资源包，可以在 `resource-packs` 写入管理员有权发布的明文目录或 ZIP。列表中靠后的包优先，输入包须包含 `assets/`。
- 若原版头颅包含 Mojang 皮肤哈希，可将 PNG 放入 `skins/<哈希>.png`，也可开启 `download-head-skins` 获取配方中实际用到的皮肤。
- `reload-on-cer-reload` 默认开启。CER 的全部、配置或配方重载成功后，CERWeb 会重新读取自己的配置，并按最新索引生成网站。管理页面触发的重载也适用。设为 `false` 可关闭这项联动。
- `auto-export` 单独控制配方索引变化后的自动导出。两个开关都关闭时，仍可执行 `/cerweb export` 手动更新。`public-permissions` 允许管理员明确公开原本要求游戏权限的配方，例如 `[slimefun.command.guide]`。带有玩家专属可见性回调的 API 配方仅在游戏中展示。
- `export-work-budget-millis` 控制每轮全局线程目录采样的时间预算，默认 `3` 毫秒。配方采样完成后，插件会发布不可变目录快照，再由后台线程完成资源扫描、搜索索引、物品详情分片、站点序列化和 FTP 清单生成。大型目录可先观察服务器 MSPT，再小幅调整此值。
- CER 通过 `recipeIndex().publicCatalog(...)` 从游戏使用的配方索引提供公开配方和工作站；手写的标准配方文件也进入同一目录。工作站按 `navigation/workstations.yml` 排序，文件夹沿用游戏的目录设置。管理员移动工作站或文件夹后，开启自动导出的站点会重新生成。
- 默认公开给普通玩家可见的已应用命名空间。若需额外公开指定命名空间，在 `public-namespaces` 列出其 ID。配方自身还要求权限时，将对应节点加入 `public-permissions`。例如服务端可配置 `public-namespaces: [customcrops, kaleidoscopecookery]` 与 `public-permissions: [kaleidoscopecookery.recipe.browse]`。CER 继续按分类路径、隐藏物品和逐玩家可见性条件筛选公开内容。
- 部署整个 `site/` 即可。HTML、CSS、JavaScript、分语言数据和实际使用的图片均在目录内。双击 `site/index.html` 也能离线浏览。配方目录、预生成搜索词与配方页面按工作站分开保存，首次浏览只加载目录索引，选中配方时再加载对应工作站页面；物品详情同样按 512 个物品一组延迟加载。搜索支持名称、配方 ID、工作站 ID、物品 ID 及用途。配方详情显示 `cer-recipe:` 地址，点击工作站目录中的图标可以查看 `cer-station:` 地址，普通物品的图标显示 `cer-item:` 地址。如果公开配方中的多个来源物品拥有相同的物品数据，搜索任一来源的完整 `cer-item:` 地址都可以找到归并后的物品。左击槽位可查询合成，右击可查询用途。查询遵守每个槽位的开关。
- 页首可以切换配方浏览器、配方展览和设置，窄屏下三个入口会排在页首第二行。“设置”页和页首共用主题与语言选项。默认折叠配方图下方的四行玩家物品栏并保留 GUI 底边。以标准 256 × 256 箱子纹理为准，从顶部 Y=0 起，隐藏 Y=139 至 214 的像素行（含首尾，共 76 px）。在设置中可恢复完整布局。选择会保存在当前浏览器中。
- 设置中的「游戏音效」默认开启。点击物品、翻页、切换分类、返回、搜索及查询成功或失败会使用服务端 CER 浏览菜单中对应的音效、音量和音调。导出器从资源包、配置的 Minecraft 启动器资产目录或本机缓存读取声音。开启 `accept-download` 后可补下载对应版本的原版声音。缺失音效会记入 `data/missing-assets.txt`。
- “配方展览”可通过 `index.html#exhibition` 直接打开。展览统计公开配方和工作站总量，并按 CER 物品 ID 分别统计原料和产物种类。合成链提供综合排名，以及制作步骤、物品种类、物品数量、分支数量四个单项榜，每榜默认展示前三名，点击「显示前10名」可展开查看至多十个不同产物。从浏览器实际能打开的制作方案中，每种产物在各榜分别取成绩最好的配方。优先列出可以从基础原料做出的方案。综合榜按整树步骤、物品种类、物品数量、分支数量和最长分支评分，每项各占 20%。每种产物在每项指标上取优先方案中的最高值作全站参照。一个实际方案在单项上达到或超过多少比例的产物，就得到该项对应的百分位分数。切换来源仍沿用全站分数。综合同分时优先最低一项百分位较高的方案。其余平分依次比较整树步骤、物品种类和分支数，跳过当前榜已比较的指标，仍相同则按配方目录顺序。整树步骤合并同一步骤的重复制作，物品种类按 CER ID 去重。物品总数为各制作步骤实际消耗的原料件数之和，加上最终目标的一批产量。中间产物按下游实际用量计数。分支按原料起点到产物的完整路径计数。表格另列最长单条分支的步数。原版和 CraftEngine 的自然生成方块可作为采集步骤的起点，精准采集矿石也按一次采集计算。点击「查看合成链画布」直接打开该产物的全屏关系图，退出全屏后会回到展览榜单。点击其余排行中的工作站、原料或产物可查看对应的配方列表。
- 配方翻页按钮旁的「导出配方图片」可将当前页保存为 PNG，保留当前语言、物品数量及物品栏折叠状态。合成链排行可以按最终产物的来源筛选，跨来源的原料仍计入完整合成链。
- 配方列表每页显示 24 条。工作站名称如「农夫乐事·烧烤架」会分成两行。配方主视图以外，单击图标可放大，点击文字或按钮则打开对应内容。键盘可在按钮上按 Alt+Enter 放大图标，按 Esc 关闭。
- 展开「配方合成链」后，画布按原料、各步加工和最终产物绘制分支。拖动画布或节点，使用滚轮、双指或加减按钮缩放。「全图」显示所有分支，「定位产物」回到目标。「全屏」可以铺满屏幕。点击节点可选中它并点亮相关方框和连线，再点同一节点可打开配方卡片。选中后，点工具栏的「剪刀」或按 Delete 可剪掉这个节点及其专用的上游分支，其他分支仍需的原料会保留。点「恢复」可还原画布。有未恢复的编辑时，刷新页面会触发浏览器的离开提示。「一键展开」会展开下方所有步骤的配方 GUI。
- 普通箱子页面使用与游戏相同的分页和槽位规划。原版工作台、熔炉、锻造台、切石机和酿造台使用对应容器坐标。自定义背景使用 CraftEngine 位图的尺寸、上升值和标题偏移。物品图支持平面贴图、常规方块模型、物品模型选择和自定义模型编号。三维模型按 256 × 256 像素投影渲染，普通平面物品使用资源包提供的贴图尺寸。动画物品采用静态帧，专用实体渲染、着色器或其他插件的动态显示可能与客户端有差异。导出目录中的 `data/missing-assets.txt` 会列出找不到图标和背景的条目。
- 网站中的纹理可以被访客保存。对外部署前请确认对应资源包允许网页发布。BlueMap 同样要求管理员同意后才从 Mojang 下载额外资源。[BlueMap 安装文档](https://bluemap.bluecolored.de/wiki/getting-started/Installation.html) · [Minecraft 使用准则](https://www.minecraft.net/usage-guidelines)


## 网页语言文件

在服务端编辑 `extdata/cer_web_plugin/lang/zh_CN/ui.json` 可以修改简体中文网页文案。按 `navigation`、`settings`、`browser` 等功能分组，例如折叠物品栏旁的说明使用 `settings.foldHint`。保留其中的 `{from}`、`{to}`、`{height}`，导出器会提供裁切范围。修改后执行 `/cerweb export` 即可生效。九种语言各有一份字典，缺少的键使用内置翻译。

导出后，每种语言在 `site/lang/<语言>/` 下有三个可离线加载的文件。下表列出简体中文的三个文件。

| 文件 | 内容 |
| --- | --- |
| `zh_CN/ui.js` | 页首、设置、展览、合成链和画布的分组文案 |
| `zh_CN/items.js` | 物品名称和 Lore，按目录索引保存同一物品的展示变体 |
| `zh_CN/recipes.js` | 配方标题和说明、工作站及工作站目录名称 |

## 游戏字体

物品名称、Lore、配方标题和槽位右下角的堆叠数量可以使用本机 Minecraft Java 版客户端的像素字形。用官方启动器运行一次对应版本，启动器会根据该版本的资产索引下载 GNU Unifont。脚本从客户端 JAR 的默认位图字库以及启动器的 Unicode 字库生成内嵌 WOFF2 的 CSS，中文等字符覆盖 Unicode 基本多文种平面中的可用字形。

以下命令在项目根目录运行。将 `GAME_DIR` 指向启动器的游戏目录，将 `CER_WEB_DIR` 指向服务端的 `plugins/CraftEngineRecipe/extdata/cer_web_plugin`。

```sh
python3 -m venv .venv-cer-fonts
.venv-cer-fonts/bin/python -m pip install Pillow 'fonttools[woff]'
.venv-cer-fonts/bin/python scripts/build-web-fonts.py \
  --minecraft-dir "$GAME_DIR" --version 26.3 --output "$CER_WEB_DIR/fonts"
```

执行 `/cerweb export` 后，导出目录中的 `assets/fonts/fonts.css` 可供离线浏览器直接使用。`FONT-SOURCES.txt` 记录客户端版本和资产来源，`FONT-LICENSE.txt` 保留客户端字体档案中的授权文件。也可在装有客户端的电脑上生成这三个文件，再将它们复制到服务端的 `extdata/cer_web_plugin/fonts/`。

## 内置网页服务器

CERWeb 默认监听 TCP 2370。第一份站点导出完成后，在服务端电脑打开 `http://localhost:2370/`。同一局域网的手机可以访问 `http://服务端的局域网IP:2370/`。变更网络或网卡时，请使用服务端当前的局域网地址。

可在 `extdata/cer_web_plugin/config.yml` 中设置监听地址和端口，然后执行 `/cerweb export` 应用设置。将 `enabled` 设为 `false` 可关闭内置服务。

```yaml
web-server:
  enabled: true
  bind: '0.0.0.0'
  port: 2370
```

内置服务只提供生成的 `site/`。端口已被占用时，控制台会记录绑定失败，静态网站仍可导出。要通过已有 HTTPS 域名访问内置服务，可让该域名所在的反向代理转发到可达的 CERWeb 地址。

## 自动发布到 FTP

在服务端的 `extdata/cer_web_plugin/config.yml` 中设置以下选项。目录使用 FTP 账号看到的路径。账号须能在此目录上传、读取、创建目录和重命名。显式 FTPS 使用 `AUTH TLS` 保护控制和数据连接。

```yaml
ftp:
  enabled: true
  host: ftp.example.org
  port: 21
  directory: '/'
  username: website
  password-env: CER_WEB_FTP_PASSWORD
  tls: true
  certificate-sha256: ''
  parallelism: 4
```

`password-env` 使用服务端进程的环境变量，也可改为 `password` 直接读取本地配置。普通 FTP 使用 `tls: false`。FTPS 默认验证证书链和主机名，对于自签证书可填写服务器叶证书的 SHA-256 指纹。并发数范围为 1 至 8，服务商限制连接数时可调低。登录成功但目录列表超时时，请检查远程 FTP 服务设置的被动端口段，以及对应的公网防火墙、安全组和 NAT 转发。

每次成功导出（包括 `/cerweb export`）后，插件会在后台对比远端文件。物品贴图沿用 `textures/` 中的内容哈希文件名，网页脚本、样式、字体、音效、语言及配方数据按 SHA-256 保存在 `cer-objects/`。同一个文件跨版本可以复用。某个数据文件有变化时会上传该文件的完整新版。供本地双击 HTML 导出合成图使用的 `data/graph-icons.js` 保存在离线包中，在线网页直接使用 PNG。

上传遇到临时错误时会退避重连，继续补传未完成的文件。文件先写入临时路径，确认大小后再改名。整版就绪后才切换根目录 `index.html`，控制台的 `FTP published` 表示已上线。远端保留当前和上一版，更早版本依据 `cer-releases/` 中的清单清理。已打开上一版的玩家仍可切换语言、播放音效。

## 合成关系图

在配方的合成链中可全屏查看关系图。点击工具栏的 ⓘ 可查看或收起框线、流向和选中颜色的图例。选中要分享的节点，点击工具栏的「复制链接」。对方打开链接后，会在网页全屏模式中看到同一配方和目标产物的关系图，并选中你分享的节点。链接通过完整的 `cer-recipe:` 地址定位配方，产物和选中节点也可以使用公开来源的完整 `cer-item:` 别名。

「下载高清图片」保存画布中剩余的节点和连线，保留手动拖动后的节点位置，并嵌入物品图标。常规尺寸导出为 2 至 3 倍 PNG，超大布局导出为可任意缩放的 SVG。在线站点与本地打开的静态页面都支持下载。网页使用 256 × 256 像素渲染三维物品模型。
