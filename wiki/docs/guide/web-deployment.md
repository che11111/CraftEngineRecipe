---
title: Deploy CER Web
sidebar_label: Deployment
---

Complete the [first export](./web.md). The settings file is `plugins/CraftEngineRecipe/extdata/cer_web_plugin/config.yml`. In this guide, `site/` is the generated directory next to that file. Run `/cerweb export` after changing settings.

| Goal | Method |
| --- | --- |
| Preview locally or work offline | Open `site/index.html` |
| Serve the website from the game server | Use built-in HTTP |
| Publish on a separate domain or GitHub Pages | Copy all files inside `site/` |
| Upload after each successful export | Use FTP or explicit FTPS |

## Built-in HTTP

By default the server listens on TCP port `2370` on all interfaces. The example below restricts access to the local machine for a private preview or a reverse proxy running on the same host. You can create the configuration file with this section before the first startup.

```yaml
web-server:
  enabled: true
  bind: '127.0.0.1'
  port: 2370
```

- Open `http://127.0.0.1:2370/` on the host. The homepage may return HTTP 503 until the first export finishes.
- For LAN access, bind to the server's LAN address. On another device, open `http://<server-lan-address>:2370/`. If the port is busy, static exports still work. Check the console and change the port.
- Built-in HTTP serves only `site/`. For an existing HTTPS domain, point your reverse proxy at a CERWeb HTTP address that it can reach.
- For offline files or external hosting only, set `web-server.enabled: false`. Exports will continue.

## Static hosting

**Publish only the contents of `site/`.** Keep the parent configuration, credentials, cache and server files private. Preserve relative paths and include the data files that the browser loads on demand.

```text
index.html
assets/      # Site images, fonts and sounds
css/         # Stylesheets
js/          # Recipe browser, exhibition and crafting chain scripts
data/        # Recipe catalog, detail files and offline icons
lang/        # Interface, item and recipe text for each language
textures/    # Item icons and recipe textures
```

The exporter keeps the front-end structure from `extensions-build/cer-web-plugin/src/main/resources/site/`. The `js/shared/` directory provides settings, language and audio scripts. The recipe browser uses `js/browser/`, crafting chains use `js/chains/` and the exhibition uses `js/exhibition/`.

The browser first loads the catalog and search index from `data/recipes.js`. Opening a recipe loads the pages for its workstation from `data/recipe-parts/`. Expanding item data loads the corresponding raw data file from `data/item-data/`, with up to 512 entries per file.

When you serve the site over HTTP or HTTPS, the browser reads icons directly from `textures/`, so you can omit `data/graph-icons.js` from the upload. Keep it in offline downloads so users who open `index.html` locally can export crafting graphs with icons.

After updating, visit the homepage and `#exhibition`, switch languages, open a workstation and export a recipe image. If the frame appears without recipes, check that `data/recipes.js`, `data/recipe-parts/` and `lang/` came from the same export.

## Automatic FTP or FTPS publishing

This feature is off by default. The following example uses a host with explicit FTPS. Replace the sample host, account and directory, then set `CER_WEB_FTP_PASSWORD` in the game server process environment. Use a dedicated remote directory because publishing replaces its `index.html`.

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

- Create `directory` in advance using the path visible to the FTP account. The account needs to read, upload, create directories, rename files and clean up old files. Set `parallelism` from 1 to 8 and reduce it if the host limits concurrent uploads.
- When `password-env` is set, CERWeb reads the password only from that environment variable. Leave `password-env` empty to use `password` in the local configuration.
- With `tls: true`, explicit FTPS (`AUTH TLS`) protects the control and data connections. By default CERWeb verifies the certificate chain and hostname. For a self-signed certificate, set `certificate-sha256` to the leaf certificate’s full SHA-256 fingerprint (64 hexadecimal digits). CERWeb then checks the fingerprint and certificate validity dates. With `tls: false`, FTP uses plaintext.

### Incremental publishing and troubleshooting

1. After each successful export, CERWeb compares remote asset names and sizes in the background. Textures keep their hashed names under `textures/`. Scripts, styles, fonts, sounds, translations and recipe data go into `cer-objects/` under their SHA-256 content hashes. The online site reads PNGs directly, so FTP skips the offline graph data in `data/graph-icons.js`.
2. Releases reuse complete files. CERWeb uploads each new, changed or incomplete file in full to a temporary path, checks its size and renames it. For retryable failures it increases the delay between connections, making up to five attempts per operation.
3. CERWeb switches the root `index.html` only after all assets and the release manifests under `cer-releases/` are ready. Look for `FTP published` in the console. Cleanup keeps the current and previous manifests and their referenced assets, so visitors with the previous version open can still switch languages and play sounds.

If login succeeds but directory listings time out, check the FTP server’s passive port range and the corresponding firewall, security group and NAT forwarding rules.
