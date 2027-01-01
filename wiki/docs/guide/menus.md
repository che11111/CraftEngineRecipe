---
title: Menu Styles and Customization
sidebar_label: Menu Customization
---

## Choose and preview a style

The five styles enabled by default are `cer_menu_cute`, `cer_menu_rough`, `cer_menu_wood`, `cer_menu_vanilla`, and `cer_menu_map`. Compare them in the [screenshot gallery](../gallery.md) or run `/cer open wood` to try the wood style.

Run `/cer manage menu-packs` in game to see installed packs. Enabled styles have an enchantment glint. Right-click for a blank preview with a back button in the directory. Left-click to toggle a pack. At least one must stay enabled. If you turn off the default here, CER selects the first remaining pack as the new default.

**After changing packs in the management screen**, CER prepares the resources. Run `/ce reload all` once after you finish making changes.

## Manage packs with commands

The following commands also work from the console. Use either a full name such as `cer_menu_wood` or the short form `wood`. The subcommand `menupacks` is an alias for `menu-packs`.

| Command | Effect |
| --- | --- |
| `/cer manage menu-packs enable wood` | Enable the wood style |
| `/cer manage menu-packs enable all` | Enable all discovered styles |
| `/cer manage menu-packs default wood` | Set wood as the server default and enable it |
| `/cer manage menu-packs disable rough` | Disable rough. If it is the current default, set a different default first |

**When you change packs by command**, CER waits for the installation to succeed, runs `menu-packs.reload-command` from `config.yml` (default `ce reload all`) and then reloads CER. Leave the setting empty to reload only CER. Wait for each installation to finish before starting another.

## Personalization

When `personalization.enabled` is on, right-click the workstation button in the main menu to choose a style, landing page, interface language and whether to restore the previous position. You can also restore default preferences. The interface supports `en_US`, `zh_CN`, `zh_TW`, `ja_JP`, `ko_KR`, `de_DE`, `fr_FR`, `es_ES`, and `ru_RU`.

- `personalization.menu-packs` limits the choice to matching enabled packs. If none match, CER lists all enabled packs.
- For players without a saved style, CER first tries `personalization.default-menu-pack` if available, then `menu-packs.default`. Check both settings when choosing a style for new players.
- With position memory enabled, pressing Esc saves your place for 3 minutes by default. Adjust `browser.remember-last-page-minutes` to change this duration.
- The global `hotkey.enabled` setting is off by default. Once enabled, the player's `Shift+F` preference defaults to on and can be turned off. See [Commands and Controls](./commands.md).

## CER Recipe Book

Players can get a paper-based CER recipe book with `/cer getbook`. Administrators can use `/cer givebook <player>`. Hold it in your main hand to use the following default gestures.

| Default gesture | Empty offhand | Item in offhand |
| --- | --- | --- |
| Left click | Item categories | Offhand recipe |
| Right click | Workstations | Offhand recipe uses |
| Sneak + left click | Search | Search |
| Sneak + right click | Targeted block recipe | Targeted block recipe |

To look up uses of the targeted block or open Personalization from the book, assign either action to a gesture in Personalization. You can also restore all default gestures there.

Administrators can enable or disable the recipe book and its optional CraftEngine crafting recipe, and edit the name and lore for their current interface language in `/cer manage` → **Plugin Settings** → **Recipe Book Settings**. The default recipe uses four gold nuggets, two sheets of paper, a book, a crafting table and a compass.

```text
Gold Nugget  Crafting Table  Gold Nugget
Paper        Book            Paper
Gold Nugget  Compass         Gold Nugget
```

## Custom buttons

Right-click an existing button in management to edit it. To add a button by hand, insert a `display` and `actions` entry into `tree` or a folder's `children` in `navigation/categories.yml` or `navigation/workstations.yml`. Omit `id` for buttons. This compass appears only for admins. It closes the current page and opens management as the player.

```yaml
tree:
  - display:
      material: minecraft:compass
      name:
        zh_CN: 打开管理页
        en_US: Open Management
    visibility: admin
    hide-inaccessible: true
    actions:
      all:
        - 'sound: UI_BUTTON_CLICK-1-2'
        - close
        - 'delay: 2t'
        - 'command: cer manage'
```

Under `actions`, set separate handlers for `left`, `right`, `shift_left`, `shift_right` and `middle`. Unspecified click types fall back to `all`. Omit the leading `/` from commands. Use `command:` or `player:` to run as the player and `console:` to run as the console. On Folia, `op:` stops the action sequence without executing that command.

After saving, run `/cer reload all` for category buttons or `/cer reload config` for workstation buttons. More examples are in `plugins/CraftEngineRecipe/example/navigation/categories-example.yml`.

## Layouts, sounds and resources

Edit page files in `plugins/CraftEngineRecipe/resources/<pack>/menu/`. In the cute pack, `browse.yml` covers categories and workstations. `utility.yml` covers management, unapplied entries and the craftable view. Check each file's `pages` list to see which screens it controls.

Under `sounds`, use a sound name or `name-volume-pitch`. An empty string disables that sound.

```yaml
sounds:
  click: minecraft:ui.button.click
  open-menu: 'BLOCK_IRON_DOOR_OPEN-1-2'
  close-menu: ''
```

Run `/cer reload config` for layout or sound changes. If you also changed textures, models or fonts, wait for CER to publish the files, then run `/ce reload all` and update the client resource pack.

Keep `.cer-resource-state.yml` in the local pack. CER uses the recorded hashes to restore missing files, update or remove unchanged bundled files, and preserve local edits. CER rebuilds `plugins/CraftEngine/resources/CraftEngineRecipe/subpacks/` on publication, so edits made directly to that copy will be lost.
