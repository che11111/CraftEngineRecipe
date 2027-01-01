---
title: Category Management
sidebar_label: Categories
---

## Make new content available to players

CER adds newly discovered, unconfigured namespaces to the unapplied list with `admin` visibility. **Applying a namespace preserves its permissions.** Regular players may still be unable to see a newly applied category.

1. Run `/cer manage unapplied` and find the content pack's namespace.
2. Right-click to edit. Select `player` for everyone, or choose `permission` and enter the required permission node. Save the settings.
3. Middle-click the namespace to apply it. Run `/cer manage applied` to check its position and hiding rules.
4. Test `/cer items` and `/cer search` with a regular player account. OPs and players with `craftenginerecipe.admin` pass namespace visibility checks automatically.

For an already applied namespace, right-click its entry to change visibility. See [admin commands](./commands.md) and the [screenshot gallery](../gallery.md).

## Management controls

Hover over a **namespace** icon. The default swap-offhand and drop keys are `F` and `Q`.

| Control | Unapplied | Applied |
| --- | --- | --- |
| Left-click | Browse categories | Browse categories |
| Right-click | Edit settings | Edit settings |
| Middle-click / creative pick | Apply | Open hiding rules |
| Shift + left-click | Open hiding rules | Move earlier |
| Shift + right-click | Edit settings | Move later |
| Swap-offhand key | — | Select or create a destination folder |
| Drop key | — | Move back to the unapplied list |

Inside a namespace, left-click a category to inspect and toggle individual items. Right-click to hide or restore the category. Shift + either mouse button toggles all its direct items. Press the swap-offhand key over a top-level category or a folder to move that category or the entire folder.

## Organize CER navigation

Paths below are relative to `plugins/CraftEngineRecipe/`.

| File | Purpose |
| --- | --- |
| `navigation/categories.yml` | Applied entries appear in `tree` order. A `folder` can list namespaces, subfolders and [custom buttons](./menus.md) under `children` |
| `navigation/categories-unapplied.yml` | Pending entries in a flat `entries` list |
| `example/navigation/categories-example.yml` | Reference examples for fields and buttons |

This example places `farmersdelight` in a Food folder and grants access to admins and players with `cer.food`. Merge the folder into the existing `tree`. Move any existing namespace entry to avoid duplicates. Substitute category IDs from your pack. Run `/cer reload all` after editing category files by hand.

```yaml
tree:
  - folder: food
    icon: minecraft:apple
    name:
      zh_CN: 美食
      en_US: Food
    children:
      - id: farmersdelight
        visibility: permission
        permission: cer.food
        hide-inaccessible: true
        hidden-categories:
          - farmersdelight:gui
        hidden-items:
          - category: farmersdelight:item_display
            items:
              - '*'
```

The example hides the `farmersdelight:gui` entry and its browsing path. It keeps the `farmersdelight:item_display` entry while hiding its direct items. Quote `'*'` or replace it with individual full item IDs. Configure subcategories and other paths separately. Only full category IDs are valid in `hidden-categories`.

## Visibility and filters

| Field | Effect |
| --- | --- |
| `visibility` | `player` allows everyone, `admin` limits access to admins, and `permission` requires a nonempty `permission` node |
| `hide-inaccessible: true` | Hide the entry and free its slot for players without access |
| `category-entry: false` | Omit the category entry. Authorized players can still search for recipes, use direct lookups and browse workstation outputs |
| `hidden-rules-affect-workstations` | Defaults to `true`. Set to `false` to skip the namespace's category and item hiding rules when filtering native workstation recipes. Recipe visibility checks still apply |
| `hide-items-without-recipes: true` | Hide items with neither a production recipe nor an ingredient use |
| `sort-by-namespace: true` | Sort items by namespace and then by ID path |

These settings control CER browsing and queries. Hiding a category leaves items, actual crafting and ingredients in other visible recipes intact.

## Subcategories in a CraftEngine pack

CER folders group menu entries. To group items inside a content pack, define child categories in the pack's `configuration/categories.yml` and reference them in the parent's `list` using a quoted `'#namespace:category_id'`. This example assumes the pack already defines the items and icons.

```yaml
categories:
  mypack:root:
    name: "<white>My Pack</white>"
    icon: mypack:icon
    list:
      - '#mypack:food'
      - '#mypack:tools'

  mypack:food:
    name: "<white>Food</white>"
    hidden: true
    icon: mypack:apple
    list:
      - mypack:apple
      - mypack:bread

  mypack:tools:
    name: "<white>Tools</white>"
    hidden: true
    icon: mypack:knife
    list:
      - mypack:knife
```

`hidden: true` keeps the child from appearing as a separate top-level entry. The parent can still display it through its reference. Run `/ce reload all`, then apply `mypack` in CER and check its visibility. To organize recipes by how they're made, see [Workstations](./workstations.md).
