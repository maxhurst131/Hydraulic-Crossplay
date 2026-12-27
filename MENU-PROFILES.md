# Adding a server menu

Hydraulic first tries its built-in integrations. For other mods, it checks the live slot layout when a Bedrock player opens a menu. A storage menu can work automatically when it uses one regular container, standard Minecraft slots in order, the player's 36 inventory slots at the end, zero data fields and the inherited click handler. Recognized furnace and crafting menus have additional result, fuel, grid and data checks. Automatic layouts offer ordinary pickup and placement. Large inventories include search.

## Describe a new machine

Create `config/hydraulic/menu-profiles.json` on the Java server and restart it. The following example describes a hypothetical press. Replace the names, indices and counts with values from the server menu implementation. The class field checks the actual Java class name. Hydraulic never loads a class from the profile.

```json
{
  "format": 1,
  "menus": [
    {
      "id": "example:press",
      "class": "com.example.menu.PressMenu",
      "title": "Press",
      "inventory": "last",
      "slots": [
        {"label": "Ingredient", "count": 2},
        {"label": "Preview", "role": "display"},
        {"label": "Product", "role": "result"}
      ],
      "dataSlots": 3,
      "meters": [
        {"label": "Progress", "value": 0, "maximum": 1, "unit": "ticks"}
      ],
      "buttons": [
        {"label": "Toggle power", "id": 2, "guardData": [2]}
      ]
    }
  ]
}
```

- Use an exact, non-vanilla registry ID. Look up available IDs in `config/hydraulic/compatibility.json`. Built-in code adapters take priority. The included profiles in the kit’s `menu-profiles.json` (source location `shared/src/main/resources/hydraulic/menu-profiles.json`) are working examples for real mods.
- `inventory` can be `first`, `last` (default) or `none`. The first two require exactly one slot for each of the 36 ordinary player inventory indices. List only the machine slots and keep them in the exact order in which the menu adds them. The sample expects 40 slots in all.
- Each slot accepts a label and optional `count`, `class` and `role`. Repeated slots receive numbered labels. A class on a group applies to every slot in it. A nested Java class uses a dollar sign. A changed class, slot count or data count prevents the menu from opening.
- A `slot` allows ordinary server-validated clicks. A `display` can be inspected and a `hidden` slot is omitted. A `result` offers a single take with an empty cursor and rechecks all machine stacks before taking. Inactive or fake slots are skipped. The automatic vanilla crafting result is handled separately.
- `dataSlots` is the exact number of menu data fields, defaulting to zero. Meter `value` and optional `maximum` are zero-based field indices. Use Refresh to read current values.
- Add buttons only for documented, player-accessible actions implemented by the server menu's `clickMenuButton`. The ID is an integer from 0 to 255. Every press requires confirmation, an empty cursor, the same open menu and unchanged slots. List any data fields that must also stay unchanged in `guardData`. Omit continuously advancing timers from that list. No arbitrary commands, mod packets or callbacks can be specified.
- A file supports up to 1 MiB. Each profile can describe up to 1,024 machine slots, 256 data fields, 12 meters and 12 actions. Unknown fields, repeated menu IDs, invalid fields and bad indices reject the whole local file. The server logs the problem and retains the bundled profiles.
- To suppress a profile or automatic layout, use an entry such as `{"id":"example:press","disabled":true}`. To replace a bundled JSON profile, specify the full new profile. This setting has no effect on built-in code adapters.

## Support multiple versions of one menu

Use an optional `variants` array in a format 1 entry when the same mod ID has different, verified Java menu classes. The first class is still required. Each alternative shares only the registered ID and title. Give every class its own complete layout. For example, two hypothetical mill menus could use these contracts.

```json
{
  "format": 1,
  "menus": [
    {
      "id": "example:mill",
      "title": "Mill",
      "class": "com.example.menu.MillMenu",
      "slots": [{"label": "Input"}, {"label": "Product", "role": "result"}],
      "variants": [
        {
          "class": "com.example.inventory.MillMenu",
          "inventory": "first",
          "slots": [{"label": "Input", "count": 2}, {"label": "Product", "role": "result"}],
          "dataSlots": 2,
          "meters": [{"label": "Progress", "value": 0, "maximum": 1}]
        }
      ]
    }
  ]
}
```

* Match the full server class name. Then check every slot, data field count and player inventory mapping. A known ID reserves that menu. If the class or layout is unknown, Hydraulic closes it even when automatic storage could otherwise accept it.
* Variants can contain `class`, `inventory`, `slots`, `dataSlots`, `meters` and `buttons`. The default inventory position is `last`. Omitted fields do not inherit the first class's slots, readouts or actions. The limits above apply to the sum across all layouts of one ID.
* Repeated classes, nested alternatives and unknown fields reject the local file. A local replacement or disable applies to **all** versions of that ID. Review any older local overrides before upgrading. Older Hydraulic builds reject the new field.
* If two releases keep the **same** class and change its layout, install one exact local profile for the running release. Never guess the meaning of a slot from the number of cells.

The shipped `naturalist:elephant` entry covers both tested versions on Fabric and NeoForge. In 2.0.7 the 25 storage slots are followed by saddle and banner. In 2.1.1 only 15 storage slots are exposed. Equipment is at menu indices 15 and 16, even though the backing container uses 27 and 28. Use the menu's actual slots. The intervening storage cells are inaccessible. See the [isolated and large server checks](integration/NATURALIST.md).

## Verify the interaction

Test on a disposable copy of the world. Compare the same menu on Java. Try an invalid input, close with a carried item, change an ingredient during confirmation, and check totals after reopening. Verify progress, permissions and distance checks. If the mod relies on virtual inventories, custom network protocols or a client-only screen, it may need a dedicated integration. Leave any unsupported controls out of the profile.
