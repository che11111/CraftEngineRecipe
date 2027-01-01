---
title: Recipe Layouts
sidebar_label: Recipe Layouts
---

## Automatic templates

For a standard chest page in a [custom recipe](./custom-recipes.md) without a custom background or content area, omit `Layout` and fixed `Slot` values to let CER position the items. The [Recipe API](./api.md) also uses automatic layouts by default.

CER chooses the template that needs the fewest pages, then the one with the fewest unused slots. A stack of nine ingots occupies one slot. Several alternatives for one ingredient also share a slot. Default templates reserve a separate slot for an API note and keep it visible on every page.

| Template ID | Ingredients per page | Results per page |
| --- | ---: | ---: |
| `3x3-1x1` | 9 | 1 |
| `1x1-3x3` | 1 | 9 |
| `2x2-2x2` | 4 | 4 |
| `3x3-3x3` | 9 | 9 |
| `4x4-4x2` | 16 | 8 |
| `6x6-1x1` | 36 | 1 |
| `6x6-2x4` | 36 | 8 |

For example, 36 ingredients and one result fit on one page. One ingredient and ten results need two pages.

To choose a template for the [press example](./custom-recipes.md), add this block at the top level of the file alongside `Workstation`. Set the template ID to `auto` to restore automatic selection. If the requested template is too small, CER logs a warning and selects a default template.

```yaml
options:
  default-layout: '3x3-1x1'
```

For a shared layout, place this block inside the specific layout ID under `recipe-layouts`, alongside `icons`. Shared layout field names are case-sensitive. Use lowercase `options`.

- **To keep fixed positions**, use `Layout` or an icon's `Slot` and omit `default-layout`. Both an explicit template and `auto` can reposition items at display time.
- **To use a chest template**, remove fixed positions and custom backgrounds. Even with `auto`, `default-layout` cannot be combined with `content-slots`, enabled `native-ui`, or a page other than `chest`.

## Choose a workstation page

The default `options.page` is `chest`. Other choices are `crafting`, `smelting`, `blasting`, `smoking`, `campfire`, `stonecutting`, `smithing`, `brewing`, `anvil`, and `tree`. The `tree` page shows tree growth with a sapling, soil conditions, and up to four types of output.

Each page other than `chest` has its own slot rules. When switching to one of these pages, keep the recipe's `Workstation` data and remove `default-layout`. Assigning a position with `Layout` or `Slot` to a workstation, information, previous, back, or next button will prevent the file from loading.

For example, add `Options: {Page: anvil}` at the file's top level. The anvil page places the base item, additional material and result in slots `20`, `22` and `24` respectively. On the brewing page, use `Role: INGREDIENT` for the brewing ingredient, `Role: CONTAINER` for the bottle and `Role: FUEL` for fuel.

## Fixed slots and automatic placement

A `Layout` has one to six quoted rows of exactly nine characters each. Slot numbers start at `0` in the top left and run left to right, ending at `53` for a six-row chest.

- Spaces and an unbound `#` leave slots empty. Other characters position the matching entries in `Icons`. Use each position marker only once. `Usage` and `Button` determine what letters such as `T` and `I` do.
- Set `Slot` directly on an icon to give it a fixed position. A matching character in `Layout` takes precedence. If you run out of characters, use keys such as `item-63` with `Slot` or automatic placement.
- `Options.Content-Slots` assigns space to items without fixed positions. `◀` reserves an ingredient slot, `▶` reserves a result slot, spaces and `#` leave gaps, and other characters accept either type. Write nine characters per row and match the row count of `Layout`. Use six rows if you omit `Layout`.

For example, add this block to the top level of the [basic press file](./custom-recipes.md). `T` anchors the workstation button. CER places the ingredient in slot `2` and the result in slot `6`. Use this example on its own, without another `Layout` or `default-layout`.

```yaml
Layout: ['T        ']
Icons:
  T: {Usage: button, Button: workstation}
Options:
  Content-Slots: ['##◀###▶##']
```

## Share a layout in YAML

Place these three files in the corresponding directories under `plugins/CraftEngineRecipe/recipes/my_pack/`. First, define the layout in `layouts/press.yml`. Each language in `title` can use its own MiniMessage formatting and CraftEngine image tags.

```yaml
recipe-layouts:
  'cer-layout:my_pack/press/1':
    title: {zh_CN: '压机', en_US: 'Press'}
    options: {page: chest}
    layout: ['T  A   B ']
    icons:
      T: {usage: button, button: workstation}
      A: {usage: ingredient}
      B: {usage: result}
```

Then reference the same [layout address](./addresses.md#layout-id) in `data/gold.yml`. Other press recipes can reuse these slot positions.

```yaml
layout-ref: 'cer-layout:my_pack/press/1'
language-scope: 'my_pack/press'
workstation:
  id: 'my_pack:press'
  icon: 'cer-item:minecraft/minecraft:anvil'
recipes:
  'my_pack:pressed_gold':
    icons:
      A: {display: 'cer-item:minecraft/minecraft:gold_ingot', amount: 9}
      B: 'cer-item:minecraft/minecraft:gold_block'
```

A recipe can override the file's top-level `layout-ref`. Declare each icon key used in the data file under `icons` in the shared layout. To reuse a layout across sources, use the full `cer-layout:` address in both the definition and reference.

### Maintain item translations separately

Finally, supply the English item name and lore in `lang/en_US.yml`. Each key under `items` is a full `cer-item:` address. For another language, create a separate file and change `item-language` and the translated text.

```yaml
item-language: en_US
scope: 'my_pack/press'
items:
  'cer-item:minecraft/minecraft:gold_block':
    name: 'Pressed Gold Block'
    lore: ['Made in the press']
```

Match `scope` to the data file's `language-scope` to give the same item different text at different workstations. Omit `scope` to provide shared translations. CER checks the shared translations if it cannot find the item in the current scope. Define each `name` and `lore` only once per scope, item and language.

Handwritten recipes can mix single and split files. To split future source exports, set `recipes.split-export: true` in `config.yml`, reload the configuration and [export the source again](./recipe-data.md). CER creates `data/` and `layouts/`, plus `lang/` when translations are available. The exporter assigns scopes by workstation and keeps recipe-specific names and lore on the corresponding icons. Set the option to `false` to restore single-file output on the next export.

## Select a layout in Java

Before calling `register`, apply one of these options to `rule` from the [API example](./api.md). Pass the returned recipe in the registration list.

```java
ApiRecipe fixed = rule.withTemplate(DefaultRecipePage.GRID_3X3_1X1);
```

To create a custom pattern, use `RecipeLayout.patterned`.

```java
RecipeLayout layout = RecipeLayout.patterned(List.of(
        "T◀◀◀#▶▶I#",
        "P###R###N"), "Press");
ApiRecipe custom = rule.withLayout(layout);
```

Java patterns use predefined markers. `T` places the workstation, `◀` an ingredient, `▶` a result, and `I` a note. `#` leaves a slot empty. `P`, `R`, and `N` place previous, back, and next controls. Keep `I` if the recipe has a note. Otherwise the note uses an ingredient slot.
