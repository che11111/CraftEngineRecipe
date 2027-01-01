---
title: Custom Display Recipes
sidebar_label: Custom Recipes
---

YAML adds recipe pages to CER. The server or source plugin still handles crafting. To publish recipes from plugin code, see the [Recipe API](./api.md).

## Add a recipe

Save the following file as `plugins/CraftEngineRecipe/recipes/my_pack/press.yml`. The press uses an anvil as its icon and shows how nine iron ingots make one block of iron.

```yaml
enabled: true
Workstation:
  id: 'my_pack:press'
  name: '<gold>Press'
  icon:
    Material: 'minecraft:anvil'
Recipes:
  'my_pack:pressed_iron':
    Icons:
      a:
        Usage: ingredient
        Amount: 9
        Display:
          Material: 'minecraft:iron_ingot'
      b:
        Usage: result
        Display:
          Material: 'minecraft:iron_block'
```

Wait for the automatic reload or run `/cer reload recipe`. Look for the Press page in the recipes for a block of iron or the uses of an iron ingot.

- Keep handwritten recipes in a separate folder. Exporting a source again replaces that source's folder.
- For a longer example, copy `plugins/CraftEngineRecipe/example/recipes/recipes-example.yml` to `recipes/my_pack/soup.yml` under the plugin folder and set `enabled: true`. Rename the copy because CER skips the `example/` and `examples/` folders and files such as `example.yml`, `example-*.yml`, and `*-example.yml`.
- CER reads `.yml` and `.yaml` files recursively. By default, recipes in one file share its top-level `Workstation`. Use `namespace:path` for ordinary keys under `Recipes`, for example `my_pack:pressed_iron`. Each key must be unique within its source. Handwritten files default to the `recipes` source. You can specify another source with a [full recipe address](./addresses.md#recipe-id).

Include at least one result per recipe. Set `Permission: server.recipes.special` under a recipe key to restrict access. Use `enabled: false` under the same key to disable that recipe or at the top level to disable the entire file.

## Configure icons

Set `Usage` on every icon. CER places ingredients and results automatically when you omit the layout. To position icons or add buttons, see [Recipe Layouts](./layouts.md).

| Usage | Purpose | Common settings |
| --- | --- | --- |
| `ingredient` | Required item | `Amount` sets the quantity. `Choices` lists alternatives. |
| `result` | Output item | `Amount` sets the quantity. `Note` adds text to the lore. |
| `decoration` | Decorative item | `Display` sets the icon. The recipe does not require this item. |
| `button` | Action | Set `Button` to `workstation`, `information`, `previous`, `back`, or `next`. |

### Ingredients and alternatives

`Amount` is a positive integer and defaults to `1`. Use `Display` for a single item and `Choices` for alternatives. Use separate icons when a recipe requires both items. With `Usage: ingredient`, set `Role` to `INGREDIENT` (default), `TOOL`, `CONTAINER`, `FUEL`, or `INFO` (display only).

For example, the following ingredient slot accepts either two carrots or two potatoes. Place it under a recipe's `Icons` section.

```yaml
a:
  Usage: ingredient
  Amount: 2
  Choices:
    - Display: {Material: 'minecraft:carrot'}
    - Display: {Material: 'minecraft:potato'}
```

### Item appearance

- `Display.Material` accepts vanilla and CraftEngine item IDs, Bukkit material names such as `gray stained glass pane`, and [full item addresses](./addresses.md#item-id). For items from another plugin, hold the item, run `/cer itemid` and copy its `cer-item:` address.
- `Display.Name` and `Display.Lore` support MiniMessage. Omit `Lore` to keep the item's original lore or use `Lore: []` to clear it.
- To preserve a third-party item's appearance, add `Data` alongside `Material` under `Display`. `Display.Data` accepts bytes from Paper's `ItemStack.serializeAsBytes()` as a Base64 string or YAML `!!binary`.

## Add buttons and decorations

Add this block at the top level of the press file alongside `Workstation` and `Recipes`. The ingredient and result still use `a` and `b`. Players can left-click the new piston to look up its recipes. Right-clicking it does nothing.

```yaml
Title: '<gold>Press'
Layout:
  - '    T    '
  - ' a  c  b '
  - '    I    '
Icons:
  T: {Usage: button, Button: workstation}
  I:
    Usage: button
    Button: information
    Information: ['<gray>Each block takes 9 iron ingots.']
  c:
    Usage: decoration
    Display: {Material: 'minecraft:piston'}
    Query-Recipe: true
    Query-Usage: false
```

`Title` supports MiniMessage. When given a list, CER uses the first entry. Recipes inherit the top-level `Title`, `Layout`, `Workstation` and `Icons`. A recipe can override these settings. Each entry in its `Icons` replaces the entire icon with the same key, leaving the others intact. To reuse a layout across files, see [shared layouts and item translations](./layouts.md).

### Click actions

`Query-Recipe` controls left-click recipe lookup and `Query-Usage` controls right-click usage lookup. Both default to enabled for ingredients, results and workstations and disabled for decorations and `Role: INFO`. Decorations are searchable by name and ID. A recipe appears in an item’s usage list only if the item serves as a real input or workstation.

- `Workstation.icon` sets the directory icon and the item to look up on click. Use `Workstation.display-icon` for a different image on the recipe page. For an enlarged icon such as a Slimefun workstation, reserve a 2×2 area with the button in the top left. All four slots share the same click actions.
- Set either query option under `Workstation` or override it on the `Button: workstation` icon. With the structured recipe format, use lowercase `query-recipe` and `query-usage` on the `workstation` and on each entry in `ingredients`, `results` and `decorations`.

## Update older handwritten menus

Replace the nested `Ingredient`, `Result` and `Decoration` sections with `Usage: ingredient`, `Usage: result` and `Usage: decoration` respectively. Move any nested `Amount`, `Choices`, `Role` and `Note` fields alongside `Usage`. Change old item references to `cer-item:<source>/<item ID>`. When using a layout from another source, write the full `cer-layout:<source>/<layout ID>` in both its definition and reference.

## Automatic reload

Automatic reload is enabled by default in `config.yml`. The polling interval accepts values from 10 to 200 ticks.

```yaml
recipes:
  auto-reload: true
  poll-interval: 20
```

CER waits for the same file state in two consecutive polls before loading changes. If YAML parsing fails, CER keeps the last valid data. Check the file name and field path in the console, fix the error, and save again.

Plugins can write a temporary file and atomically replace the target YAML file. To collect recipes from a running plugin, see [Develop a recipe source extension](./extension-development.md).
