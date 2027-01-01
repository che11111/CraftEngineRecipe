---
title: 部署 CER Web
sidebar_label: 网站部署
---

先完成[安装与导出](./web.md)。配置文件是 `plugins/CraftEngineRecipe/extdata/cer_web_plugin/config.yml`。以下的 `site/` 指同一目录下生成的网站。每次修改配置后，执行 `/cerweb export`。

| 使用场景 | 选择 |
| --- | --- |
| 本机或离线查看 | 打开 `site/index.html` |
| 随游戏服务器提供访问 | 使用内置 HTTP 服务 |
| 独立域名、GitHub Pages 等静态站点 | 复制 `site/` 内的完整文件 |
| 每次成功导出都自动上传 | 使用 FTP 或显式 FTPS |

## 内置 HTTP 服务

默认开启，监听所有网络接口的 TCP `2370` 端口。下方配置将访问范围限制到本机，适合预览或同机反向代理。如果还没启动过 CERWeb，可以预先创建上述配置文件并写入此段。

```yaml
web-server:
  enabled: true
  bind: '127.0.0.1'
  port: 2370
```

- 在服务器上访问 `http://127.0.0.1:2370/`。首次导出完成前，首页可能返回 HTTP 503。
- 需要局域网访问时，将 `bind` 设为服务端的局域网地址，其他设备使用 `http://<服务端局域网地址>:2370/`。端口冲突时静态网站仍能导出，请按控制台提示更换端口。
- 内置服务只提供 `site/` 目录。已有 HTTPS 域名时，可将反向代理的上游指向代理能够访问的 CERWeb HTTP 地址。
- 仅需离线文件或外部静态托管时，设 `web-server.enabled: false`。关闭 HTTP 后仍能正常导出。

## 静态托管

**只发布 `site/` 里面的文件。** 不要上传上层的 `config.yml`、登录凭据、缓存或服务端目录。保留原有相对路径，避免只复制入口或漏掉按需加载的数据。

```text
index.html
assets/      # 网站图标、字体和音效
css/         # 样式
js/          # 浏览器、展览、合成链等脚本
data/        # 配方目录、详情分片和离线图标
lang/        # 各语言的界面、物品和配方文本
textures/    # 物品及配方贴图
```

导出器保留 `extensions-build/cer-web-plugin/src/main/resources/site/` 中的前端目录结构。`js/shared/` 提供设置、语言和音效，`js/browser/` 负责浏览与查询，`js/chains/` 和 `js/exhibition/` 分别对应合成链与配方展览。

浏览器先加载 `data/recipes.js` 中的目录和搜索索引。打开配方时，再从 `data/recipe-parts/` 加载对应工作站的配方页面。展开物品数据时，浏览器从 `data/item-data/` 读取原始物品数据，每个文件最多包含 512 条记录。

通过 HTTP 或 HTTPS 托管时，浏览器直接从 `textures/` 加载贴图，上传时可以跳过 `data/graph-icons.js`。如果要让用户下载网站后双击 `index.html` 离线导出带图标的合成关系图，请在离线包中保留这个文件。

更新后打开首页和 `#exhibition`，切换语言，点开一个工作站并导出配方图片。如果能看到外框却没有数据，先核对 `data/recipes.js`、`data/recipe-parts/` 和 `lang/` 是否来自同一次导出。

## 自动发布到 FTP 或 FTPS

默认关闭。下面的示例使用支持显式 FTPS 的主机。将示例地址、账号和目录改为自己的值，为服务器进程设置 `CER_WEB_FTP_PASSWORD` 环境变量。远端目录请专用于此站点，发布时会替换其中的 `index.html`。

```yaml
ftp:
  enabled: true
  host: ftp.example.org
  port: 21
  directory: '/recipes'
  username: website
  password-env: CER_WEB_FTP_PASSWORD
  tls: true
  certificate-sha256: ''
  parallelism: 4
```

- `directory` 是 FTP 账号可见的路径，请提前建好。账号需要读取、上传、建目录、重命名和清理旧文件的权限。`parallelism` 允许 1 至 8 个并发上传连接，主机限制连接数时可调低。
- 指定 `password-env` 后，CERWeb 只从对应环境变量读取密码。若改用本地配置的 `password`，请将 `password-env` 留空。
- `tls: true` 使用显式 FTPS（`AUTH TLS`）保护控制和数据连接。默认校验证书链和主机名。使用自签证书时可在 `certificate-sha256` 指定叶证书的完整 SHA-256 指纹（64 位十六进制），此时按指纹和证书有效期校验。`tls: false` 使用明文 FTP。

### 增量发布与故障排查

1. 每次成功导出后，CERWeb 在后台按文件名和大小对比远端资源。贴图保留 `textures/` 下的哈希文件名，脚本、样式、字体、音效、语言和配方数据按内容的 SHA-256 存入 `cer-objects/`。线上网站直接读取 PNG，FTP 发布会跳过仅离线导图使用的 `data/graph-icons.js`。
2. 已有的完整资源可跨版本复用。新增、变化或不完整的文件会整份上传到临时路径，核对大小后再改名。遇到可重试的临时错误时，插件会延长重连间隔，同一操作最多尝试五次。
3. 所有资源和 `cer-releases/` 中的清单就绪后，才切换网站根目录的 `index.html`。控制台出现 `FTP published` 表示新入口已上线。清理时保留当前和上一版清单及其引用的资源，已打开上一版的访客仍可切换语言和播放音效。

如果登录成功但列目录超时，请检查 FTP 服务的被动端口范围，以及防火墙、安全组和 NAT 转发是否允许这些端口。
