---
title: CER Web settings and public visibility
sidebar_label: Settings and visibility
---

Edit `plugins/CraftEngineRecipe/extdata/cer_web_plugin/config.yml` and run `/cerweb export`. The examples below cover different sections of this file. Edit the existing keys to avoid duplicates.

## Choose what visitors can see

CERWeb starts with the permissions of a regular non-operator. Empty lists still allow recipes that are already public.

```yaml
public-namespaces: []
public-permissions: []
```

Suppose the applied `customcrops` namespace is visible only to admins in game, but you want to show it on the website. You also want to include recipes that require `slimefun.command.guide`. Use the following settings.

```yaml
public-namespaces: [customcrops]
public-permissions: [slimefun.command.guide]
```

- `public-namespaces` makes additional applied namespaces public. Apply a namespace in the [category manager](./categories.md) first. Hidden category and item rules still apply.
- `public-permissions` adds permission nodes for the exporter. Publishing a namespace still leaves individual recipe permissions in effect. API recipes with per-player visibility callbacks stay in the game.
- A recipe is excluded if a result or its workstation icon is hidden, or if no visible option remains for a required ingredient.

:::warning[Review the exported files before publishing]
Static pages have no Minecraft account checks. Anyone with access to the site can read its exported data and images. Check restricted items, shop coordinates and prices. After restricting access, export again and replace the old public copy.
:::

CERWeb reads the in-game recipe index through `recipeIndex().publicCatalog(...)`. The same filters apply to handwritten standard recipes. Workstations follow the order in `navigation/workstations.yml` and the in-game folder structure. With automatic exports enabled, moving a workstation or folder updates the site.

## Schedule exports

```yaml
auto-export: true
reload-on-cer-reload: true
export-work-budget-millis: 3
```

- `auto-export` runs when the first index is ready and when the catalog changes.
- `reload-on-cer-reload` rereads the settings and exports after a successful CER `all`, `config` or `recipe` reload, including reloads from the management menus. Set both switches to `false` for manual exports only.
- `export-work-budget-millis` limits the time spent sampling the catalog on the global thread in each pass. Background workers then use an immutable catalog snapshot to scan resources, build the search index, split item data into files, write the site and prepare the FTP manifest. Monitor MSPT during an export before tuning this value.

## Supply textures, sounds and item icons

```yaml
accept-download: false
minecraft-client: ''
minecraft-launcher: ''
resource-packs: []
download-head-skins: false
```

1. For missing vanilla icons, point `minecraft-client` to a Minecraft Java client JAR that matches the server version. Alternatively, leave it empty and enable `accept-download`. CERWeb finds the client in Mojang’s version manifest, verifies the download size and SHA-1 and caches the file as `cache/<version>.jar`. This switch also allows downloads of required sounds. Offline sounds come from resource packs, local caches and launcher assets. Set `minecraft-launcher` to the game directory containing `versions/` and `assets/` or leave it blank for the system default.
2. CERWeb reads enabled CraftEngine source packs even if the ZIP distributed to players is encrypted. CraftEngine’s `merge-external-folders` and `merge-external-zip-files` under `resource-pack` resolve relative to `plugins/`. Add extra unencrypted directories or ZIP files containing `assets/` to CERWeb’s `resource-packs`. Later entries take priority. Relative paths in CERWeb settings start in the directory containing this configuration file.
3. Put cached player head textures under `skins/<texture-hash>.png` or enable `download-head-skins` to fetch referenced textures. After exporting again, check `site/data/missing-assets.txt`.

### When the website looks different from the game

- Chest menus follow the in-game page and slot layout. Crafting tables, furnaces, smithing tables, stonecutters and brewing stands use their own container coordinates. For a misaligned custom background, check the CraftEngine bitmap size, `ascent` and title offset.
- Item icons support flat textures, block models, item model selection and `CustomModelData`. The exporter renders 3D models at 256 × 256 pixels and uses the pack’s texture dimensions for flat items. Supported animated textures use frame settings from `.mcmeta` to produce APNG images. Special entity renderers, shaders and plugin-driven effects may look different in game.

## Optional game fonts

To use game fonts in item names, lore, recipe titles and stack counts, first launch the matching client once. The script builds CSS with embedded WOFF2 fonts from the client’s bitmap glyphs and the launcher’s copy of GNU Unifont. Run the following example for 26.3 from the CER source repository root. Set `GAME_DIR` to your game directory containing `versions/` and `assets/`.

```sh
GAME_DIR='/path/to/minecraft'
python3 -m venv .venv-cer-fonts
.venv-cer-fonts/bin/python -m pip install Pillow 'fonttools[woff]'
.venv-cer-fonts/bin/python scripts/build-web-fonts.py --minecraft-dir "$GAME_DIR" --version 26.3 --output ./cer-web-fonts
```

Copy the generated `fonts.css`, `FONT-SOURCES.txt` and `FONT-LICENSE.txt` together into `plugins/CraftEngineRecipe/extdata/cer_web_plugin/fonts/` on the server. Run `/cerweb export`. The exporter copies these files to `site/assets/fonts/` for offline use. The text files record the font sources and license.

## Website name, images and footer

```yaml
website:
  server-name: 'Example Survival'
  logo: ''
  favicon: ''
  footer-copyright: ''
```

`server-name` appears in the header and browser tab. For `logo` and `favicon`, enter an existing file path such as `branding/logo.png`. Both support PNG, JPEG and WebP. The favicon can also use ICO. Blank paths use the bundled images.

Leave `footer-copyright` blank for a localized footer. A value here overrides every language. For language-specific text, edit `copyright` in `lang/<locale>/ui.json`. Preserve any placeholders in other strings. Missing keys use bundled translations.

## Edit the web dictionaries

Each of the nine languages has a `lang/<locale>/ui.json` dictionary grouped by feature, including `navigation`, `settings` and `browser`. To change the English inventory hint, edit `foldHint` under `settings` in `lang/en_US/ui.json`. Keep `{from}`, `{to}` and `{height}` so the page can insert the crop range and height.

Save and run `/cerweb export`. Each language gets three offline files under `site/lang/<locale>/`. The next export replaces any direct edits to these files.

| File | Contents |
| --- | --- |
| `ui.js` | Header, settings, exhibition, crafting chain and graph controls |
| `items.js` | Item names and lore, including display variants stored by catalog index |
| `recipes.js` | Recipe titles and notes, workstation names and folder names |

Next, choose [offline use, built-in HTTP, static hosting or automatic deployment](./web-deployment.md).
