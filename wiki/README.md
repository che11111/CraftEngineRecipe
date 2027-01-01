# CraftEngineRecipe Wiki

这里是 CER 中英文使用指南的 Docusaurus 源码。中文指南位于 `docs/guide-zh/`，英文指南位于 `docs/guide/`，首页位于 `src/pages/index.tsx`。

## 本地预览

在 `wiki/` 目录下使用 Node.js 22 构建并预览完整站点。

```sh
npm ci
npm run typecheck
npm run build
npm run serve
```

编辑指南时可以用 `npm start` 实时预览 Wiki。

## 发布 Wiki

首次发布时，在主仓库的 Settings → Pages → Build and deployment 中选择 GitHub Actions。

`main` 分支上的 `wiki/` 或 [Pages 工作流](../.github/workflows/pages.yml) 更新后，工作流会构建并发布 `wiki/build/`，站点入口为 `/CraftEngineRecipe/`。也可以在 Actions 中手动运行 **Wiki**。拉取请求只验证构建。

## 本地预览 Paper 26.3 示例

仓库根目录的 `webdemo/` 仅用于本地预览。Git 忽略此目录，Wiki 构建和 GitHub Pages 发布均不依赖它。

1. 在测试服执行 `/cerweb export`，等待导出完成。
2. 用 `plugins/CraftEngineRecipe/extdata/cer_web_plugin/site/` 中的内容更新本地 `webdemo/`，确认入口为 `webdemo/index.html`。
3. 在仓库根目录执行 `python3 -m http.server 8765 --bind 127.0.0.1 --directory webdemo`，浏览器访问 `http://127.0.0.1:8765/`。

如需单独托管示例，请先核对配方和素材的公开分发许可，并检查导出目录中是否含有配置、备份或凭据。详见[部署 CER Web](./docs/guide-zh/web-deployment.md)。
