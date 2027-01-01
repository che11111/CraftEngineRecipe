---
title: Commands and Controls
sidebar_label: Commands
---

## Player commands

`/cg` and `/browser` are aliases for `/cer` and accept the same subcommands.

| Command | What it does |
| --- | --- |
| `/cer` | Open the menu or resume a saved page if position memory is enabled |
| `/cer items` | Browse item categories |
| `/cer craft`, `/cer table` | Browse outputs by [workstation](./workstations.md) |
| `/cer search` | Open [item search](./search.md) |
| `/cer hand` | Find recipes that produce the item in your main hand |
| `/cer target` | Find recipes for the block under your crosshair, up to 6 blocks away |
| `/cer getbook` | Receive the [CER recipe book](./menus.md) when enabled |
| `/cer open <pack>` | Open an enabled style for this session, for example `/cer open wood` |

## Menu controls

| Control | Result |
| --- | --- |
| Sneak and press the swap-offhand key, usually `Shift+F` | Same as `/cer`. The global shortcut is off by default |
| Left-click / right-click an item | View recipes / view uses |
| Left-click / right-click the query button | Look up the main-hand item / targeted block |
| Left-click / right-click the search button | Enter a keyword / toggle the craftable view |
| Left-click / right-click the workstation button | Toggle the workstation view / open Personalization when enabled |
| Left-click / right-click outside a recipe window | Go back one step / return directly to the original browser view |
| `Esc` | Close the menu |

The shortcut follows the client's key bindings. Once an admin sets `hotkey.enabled: true` in `config.yml` and runs `/cer reload config`, players can opt out in Personalization. Pressing the swap key alone still swaps items.

## Admin commands

These operations require `craftenginerecipe.admin`, which OPs have by default. Opening a management screen or inspecting a held item requires a player.

| Command | What it does |
| --- | --- |
| `/cer manage` | Open the management home page |
| `/cer manage applied` | Edit applied [categories](./categories.md), order and hiding rules |
| `/cer manage unapplied` | Review and apply newly discovered namespaces |
| `/cer manage work-station` | Manage workstation folders, order and buttons. Also accepts `workstation` or `workstations` |
| `/cer manage integrations` | Manage [integrations and presets](./integrations.md). From the console, resend the setup prompt to online admins |
| `/cer manage menu-packs` | Preview and toggle packs. The console can use the `enable`, `disable` and `default` forms in [Menu Customization](./menus.md) |
| `/cer itemid` | Show the CER address of the main-hand item and copy the address or the command to open its recipe |
| `/cer openrecipe <player> <CER-item-address>` | Open a recipe for an online player using that player's visibility rules. Supports the console |
| `/cer givebook <player>` | Give an online player a recipe book when enabled. Supports the console |

For example, hold a crafting table, run `/cer itemid`, copy the command from chat and replace the name with that of an online player.

```text
/cer openrecipe Alex cer-item:minecraft/minecraft:crafting_table
```

The [item address](./addresses.md#item-id) format is `cer-item:<provider>/<item-id>`. For custom items, copy the address to avoid confusing the provider with the item namespace.

In the regular browser, admins can middle-click an obtainable item icon or press the swap-offhand key over it to receive one item. On management screens these controls edit entries.

## Reloading and exporting

The console can run the following commands and diagnostics. Omit the leading `/` in the console. **Re-exporting replaces the entire source directory.** Back up manual edits first. See [Recipe exports and refreshes](./recipe-data.md) for source IDs and automatic export options.

| What changed | Action |
| --- | --- |
| General settings, language, menu layout or workstation navigation | Run `/cer reload config`. Ordinary edits do not require a recipe index rebuild |
| YAML under `recipes/` | Automatic detection is on by default. Run `/cer reload recipe` to reread files immediately and retry missing exports as configured |
| A source plugin changed recipes that were already exported | Run `/cer export <source>` or `/cer export all` to refresh the exported files. Use Tab to see source IDs |
| Category files edited by hand, or a full refresh needed | Run `/cer reload all` to rebuild categories and indexes. Each source's settings determine whether its existing data is exported again |
| CraftEngine content packs or published subpack assets | Run `/ce reload all`. By default CER refreshes its CraftEngine source after this reload |
| Web settings, translations or public visibility | With [CER Web](./web.md) installed, run `/cerweb export` to regenerate the static site from the current index |

## Diagnostics

| Command | What it does |
| --- | --- |
| `/cer debug status` | Show the environment, index versions, memory, extensions and source health |
| `/cer debug sources` | Show source versions, modes, files and failures |
| `/cer debug integrity` | Check for duplicate recipe IDs and broken result or usage index links |
| `/cer debug performance [reset]` | View performance statistics or add `reset` to clear them |
| `/cer debug recipes` | Export recipe diagnostics as JSON |
| `/cer debug report` | Export a consolidated JSON diagnostic report |
