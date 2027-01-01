---
title: Install CER Web and export a site
sidebar_label: Installation and export
description: Export public CER recipes to a static site that players can search, share and open offline.
---

CERWeb exports public CraftEngineRecipe (CER) recipes, items, workstations and textures to a static website. Players can browse recipes and crafting chains without connecting to the game server.

## First export

:::warning[Check network access before the first start]
The built-in HTTP server listens on `0.0.0.0:2370` by default. Anyone who can reach this port can read the site. For a private preview, create the [web server settings](./web-deployment.md) before starting CERWeb and bind to `127.0.0.1` or disable HTTP.
:::

1. Follow the [quick start](./getting-started.md) to install CraftEngine and CER. Check that a regular player can find a recipe you want to publish.
2. Stop the server. Put `cer-ext-web_v<version>.jar` in **`plugins/`** alongside CER. Paper or Folia loads CERWeb directly. The `plugins/CraftEngineRecipe/extensions/` folder is for [recipe sources](./extensions.md).
3. Start the server. By default, CERWeb exports the site when the CER index is ready. The console or a player with `craftenginerecipe.admin` can also run `/cerweb export` to reread the web settings and request an export. The request waits if CER is rebuilding its index.
4. Wait for confirmation in the console. On the server computer, open `http://127.0.0.1:2370/` or open `site/index.html` directly. Search for a known item and check its recipe, textures and translations.

If CERWeb lands in `extensions/` by mistake, CER checks the JAR at startup or reload. It moves first installs to `plugins/` and newer builds to Paper’s update folder (normally `plugins/update/`). CER removes identical copies and reports conflicting files with the same version in the console. Check the destination, resolve any conflicts and restart the server fully.

## Find the files

All paths below are relative to `plugins/CraftEngineRecipe/extdata/cer_web_plugin/`.

| Path | Contents |
| --- | --- |
| `config.yml` | Export settings, visibility, branding and publishing |
| `lang/en_US/ui.json` | Editable English interface text. Each language has its own directory. |
| `site/index.html` | Website entry point. Keep the asset directories alongside it. |
| `site/data/missing-assets.txt` | Missing textures, backgrounds or sounds, when any are missing |

Publish **the complete contents of `site/`**. Each export rebuilds that directory. Edit the [settings and dictionaries](./web-settings.md) to change the server name, footer or translations.

## When to export again

| Change | Manual refresh |
| --- | --- |
| A source plugin changed its recipes | Wait for the source to load, run `/cer export <source-id>`, check the game, then run `/cerweb export` |
| A custom recipe file changed | Run `/cer reload recipe`, wait for the new index, then run `/cerweb export` |
| Only web settings, translations or images changed | Run `/cerweb export` |

Skip the last step if an [automatic export](./web-settings.md) already picked up the change. Read [exporting and refreshing recipes](./recipe-data.md) before running `/cer export`, which replaces the chosen source's output directory.

## Browse and share

Search by name, item ID, recipe ID or workstation ID. Matching products appear first, with up to 24 recipes per page. When CER merges items from several public sources because their data matches, you can search by the complete `cer-item:` address from any of those sources.

| Goal | Action |
| --- | --- |
| Find a [CER address](./addresses.md) | The recipe view shows `cer-recipe:`. Click a workstation icon in the directory for `cer-station:` or an item icon in the list for `cer-item:` |
| Inspect an item | Expand **Item data** in the enlarged view to see material, model, enchantments and other details. With a button containing an icon focused, press `Alt+Enter` to enlarge and `Esc` to close |
| Find recipes and uses | Left-click a slot in the recipe view for crafting recipes or right-click for uses. Each slot controls which lookups are available |
| Save a single recipe page | Click **Export recipe image** next to the page controls. The PNG keeps the current language, stack counts and inventory layout |

The header and **Settings** share the same language and theme controls. Desktop users can switch between four columns and a top bar. Narrow screens use the top bar automatically. Your browser remembers these preferences.

- **Collapse player inventory** is on by default. On the standard 256 × 256 chest texture, counting from Y=0 at the top, this hides rows 139 through 214 (76 pixels) and keeps the bottom border. Turn it off to show all four inventory rows.
- **Game sounds** are on by default. Clicks, page turns, category changes, back navigation, searches and lookup results use the sounds, volume and pitch configured for CER’s in-game menus.

### Crafting chains and graphs

Open **Crafting chain** to see base materials and crafting order. Choose **Expand all** to see the recipe for each step. If a recipe cycle needs an item from outside the chain to get started, the item is marked **External input for cycle**.

- Drag the canvas or a node and zoom with the wheel, pinch gestures or the zoom buttons. Use **Fit diagram** to see all branches and **Focus target** to return to the product. The ⓘ legend identifies solid material flows and dashed links from workstations to the steps that use them.
- Click a node label to highlight its connections. Click it again to preview the recipe if available. **Cut branch** or `Delete` removes the selection and its exclusive upstream branches. Other branches keep their shared inputs. **Restore canvas** resets cuts and positions. Your browser may ask for confirmation when refreshing an edited graph.
- Select a node and choose **Copy link** to share that step with someone who can access the same site. The link identifies the recipe by its `cer-recipe:` address and accepts public `cer-item:` aliases for the output and selected node. It opens the full-screen graph with the node selected.
- To share your edits, choose **Download HD image**. This preserves the remaining nodes, links, icons and positions. Typical graphs use a 2× or 3× PNG. Large graphs and failed PNG conversions use SVG. Downloads also work offline.

## Read the recipe exhibition

The recipe exhibition (`index.html#exhibition`) counts public recipes, workstations and items. It counts ingredient types and product types separately by CER item ID. Select a name in the workstation, ingredient or product rankings to open its recipe list.

**Crafting chain rankings** include an overall board and four separate boards for steps, item types, item count and branches. Each board favors plans that can start without breaking a cycle and keeps the best plan per product for that board. Expand the top three to see up to ten products. Filtering by product source still includes ingredients from other sources and preserves site-wide scores. Choose **View chain canvas** to open a full-screen graph. Exiting it returns you to the board.

| Metric | Calculation |
| --- | --- |
| Crafting steps | Count each step across the tree once, even if it takes several batches |
| Item types | Count distinct CER item IDs across base materials, intermediates and the target |
| Item count | Add the inputs consumed at every step and one batch of the target output. Count intermediates by the amount actually consumed downstream |
| Branches | Count complete paths from starting materials to the target |
| Longest branch | Count the steps on the longest individual path |

For example, when two branches need the same intermediate product, CER Web combines demand before rounding up the number of batches. Naturally generated vanilla and CraftEngine blocks can start a gathering chain. Mining an ore with Silk Touch also counts as one gathering step.

<details>
<summary>Overall score and tie-breaking</summary>

Each product supplies one reference value per metric. If any plan can start without breaking a cycle, use the highest value among those plans. Otherwise, use the highest value among all its plans. Each actual plan scores the percentage of products whose reference value is at or below its own value. For example, if 80 out of 100 products have a step reference at or below this plan’s step count, it scores 80 for steps. The overall score averages the five metrics, each weighted at 20%.

For equal overall scores, the plan with the higher lowest metric score ranks first. Remaining ties on any board use steps, item types and branches in that order, skipping any metric already compared. Catalog order resolves the final tie.

</details>
