# ActiveDuels

A standalone, dependency-free 1v1 duel plugin for Spigot/Paper servers. One JAR, compiled for Java 8, running from **Minecraft 1.13.2 through 26.x** (tested on 1.13.2, 1.16.5, 1.20.6, 1.21.11, 26.3 and 26.4.1).

Players challenge each other with `/duels <player>` (or the short alias `/ad <player>`), pick a premade ladder kit or bring their own gear, fight in a generated colosseum-style arena while spectators watch through a red glass barrier, and get everything restored afterwards.

No WorldEdit. No ProtocolLib. No Vault. No libraries to download. The arena schematic format, selection wand, kit editor, GUI framework, rollback journal, enchantment engine and optional lifesteal plugin hooks are all built in.

> **Download:** grab `ActiveDuels-1.1.0.jar` from the [v1.1.0 release](https://github.com/chiragwastaken/active-duels/releases/tag/v1.1.0) and drop it into `plugins/`.

---

## Highlights

- **Simple challenge flow**: `/ad <player>` opens a GUI; pick a kit, optionally toggle **Enchanted**, and send a request. The target receives clickable **Accept / Decline** buttons in chat plus `/ad accept <player>` / `/ad deny <player>`.
- **Two fight styles**
  - **Premade kit**: both fighters receive the same kit.
  - **Bring your own**: use your **current inventory** as-is, or pick one of your **saved personal kits** (your opponent gets a copy of it).
- **Six ladder kits**: Ladder, Copper, Iron, Gold, Diamond, Netherite. Each has an **unenchanted** and an **Enchanted** variant, and every kit carries **16 cobblestone + 4 golden apples** in hotbar slots 8 and 9 (kit slot indexes 7 and 8).
- **Enchanted variant (vanilla only, maximum loadout)**: every gear item receives **every vanilla enchantment for its type at its maximum level**. Every armor piece (helmet, chestplate, leggings, boots) gets the full armor family: all four Protection types, Thorns, Unbreaking, Mending, Respiration, Aqua Affinity, Feather Falling, Depth Strider, Frost Walker, Soul Speed, Swift Sneak, Binding Curse and Vanishing Curse. Swords get all weapon enchants (Sharpness, Smite, Bane of Arthropods, Knockback, Fire Aspect, Looting, Sweeping Edge, Unbreaking, Mending, Vanishing Curse); axes get those plus Efficiency, Fortune and Silk Touch; pickaxes/shovels/hoes get Efficiency, Fortune, Silk Touch, Unbreaking, Mending and Vanishing Curse; spears get all weapon enchants plus **Lunge III**. Only `minecraft:` enchantments are applied: custom enchantments from other plugins, potion effects, and non-gear items such as golden apples and cobblestone are never enchanted. New vanilla enchantments added by future server versions are picked up automatically when they apply to an item.
- **Personal kits + safe editor**: save your inventory as a kit, or build one in a 41-slot editor. Items used as templates are always returned.
- **Premade kit management**: owners can create, edit, rename, re-describe, re-icon, replace from inventory and delete premade kits in-game. `/ad kitadmin preview <id> true` prints the exact enchanted loadout.
- **Procedural round arena with a diggable underlay**: a dirt/coarse-dirt/stone fighting circle, obsidian rim, red stained glass barrier, stone-brick spectator gallery and a tall decorated outer wall. Below every column are **up to 10 layers of mixed dirt, cobblestone, stone, andesite, granite, diorite, tuff and deepslate, ending in a solid bedrock layer**. Fighters can dig through the floor and all 10 layers right down to the bedrock, but never break the bedrock, the obsidian/glass rim, the outer wall or anything above the build ceiling. Generated at runtime so it adapts to the server version, then saved as its own `.adschem` template.
- **Full arena toolkit**: generate, select with a built-in wand, save any build as a custom arena, set spawns/centre/radii, re-save after editing, paste the stored template, teleport, enable/disable/delete.
- **Spectators**: a live duel list, clickable chat button, dedicated gallery, boss bar timer, blocked from crossing the red glass, teleported back if they try, and returned to where they came from on leave, disconnect or duel end.
- **Fair fights with rollback**: countdown freeze, vanilla walking/running speed (never modified), cylindrical boundary that follows fighters underground, only the two fighters can damage each other, kits are stripped/restored, own inventories are fully restored, every block change (including dug underground blocks) is journaled and rolled back when the duel ends.
- **Lifesteal plugin integration**: `/ad integrations` lists detected lifesteal plugins. By default (`lifesteal.count-duel-deaths: false`) a duel death **never takes a heart, never gives a heart and never eliminates/bans a fighter**; set it to `true` if you want your lifesteal plugin to handle duel deaths normally. Works with free, paid and closed-source plugins; see [Lifesteal plugin integration](#lifesteal-plugin-integration).
- **Stats and leaderboard**: wins, losses, win rate, current and best win streaks; clickable rematch button after each duel.
- **Nothing else required**: one ~210 KB JAR; configuration lives in `plugins/ActiveDuels/`.

---

## Compatibility

Compiled against **Spigot API 1.13.2** with `--release 8` and `api-version: '1.13'`. Items, blocks, enchantments and sounds added after 1.13 (copper, netherite, spears, lunge, mace, deepslate, ...) are resolved by name at runtime with version-appropriate fallbacks.

| Server | Paper build tested | Java used | Verified with |
| --- | --- | --- | --- |
| 1.13.2 | 657 | 8 | Full Mineflayer E2E: GUI, enchanted duel, death/restore/stats, BYOK, spectator, rollback, forfeit |
| 1.16.5 | 794 | 8 | Full Mineflayer E2E (same suite) |
| 1.20.6 | 151 | 21 | Mineflayer E2E gameplay flow (1.20.6 test client cannot read some item tooltips; see `tests/e2e/README.md`) |
| 1.21.11 | 133 | 21 | Full Mineflayer E2E suites: core, kits/editor/admin, disconnect/reconnect |
| 26.3 | 278 | 25 | Boot + RCON smoke: default arena, kit/enchantment preview incl. Lunge III + copper + netherite, generate/info/resave/paste/delete, reload |
| 26.4.1 | 90 (beta) | 25 | Boot + RCON smoke: default arena, enchantment preview incl. Lunge III, generate/resave/delete, reload |

- Works on **Paper** and other Bukkit/Spigot-derived servers that keep the 1.13+ Bukkit API.
- **Java 8+ bytecode**, so the same JAR runs on Java 8, 11, 17, 21 and 25 servers.
- **Folia is not supported** (the plugin uses the classic Bukkit scheduler and global Bukkit events).
- Minecraft 1.12.2 and older are not supported (the 1.13 flattening is the compatibility floor; there are no legacy material/block-data code paths).
- Chat uses legacy `§`/`&` colour codes and Spigot chat components for clickable buttons. Paper marks `ChatColor` deprecated but still supports it through 26.x; the plugin has a plain-text fallback if chat components are ever unavailable.

### Version-adaptive kit content

| Added in Minecraft | Used by | On older servers |
| --- | --- | --- |
| Copper armour, tools, sword (1.21.9) | Copper kit | Falls back to **chainmail armour + stone tools/sword**; copper spear falls back to a copper sword on 1.21.9-1.21.10 |
| Netherite gear (1.16) | Netherite kit | Falls back to **diamond** gear |
| Spears + Lunge (1.21.11) | Spear slot of every kit | A **tier-matched extra sword** fills the spear slot; no Lunge |
| Deepslate bricks/tiles, tuff, deepslate underlay (1.17) | Arena walls and underlay | Falls back to stone bricks / stone / cobblestone |
| Newer vanilla enchantments (Soul Speed, Swift Sneak, Density, Breach, Wind Burst, ...) | Any enchanted gear item | Applied automatically when the server has them and the item supports them. Custom enchantments from other plugins are never applied |

### Upgrading from v1.0.0

No manual migration is needed:

- **Arena underlay**: when the plugin starts and finds a bundled round arena created by v1.0.0, it adds the 10 mixed layers and the bedrock layer **below the existing floor**, expands the template bounds and rewrites the `.adschem` file. The floor, wall, gallery and anything players built above the floor are untouched. If the world has less than 11 blocks between the floor and the world minimum (for example a superflat world), as many layers as fit are placed and the bottom layer is always bedrock.
- **Kit supplies**: existing `kits.yml` premade kits receive 16 cobblestone + 4 golden apples in empty hotbar supply slots (in-game hotbar slots 8 and 9, kit slot indexes 7 and 8); items an owner already placed there are kept.
- **Config**: existing `config.yml` files automatically get the new `lifesteal` section appended with its comments and the default `count-duel-deaths: false`. Existing values are never changed.
- **Enchantments**: the new vanilla-only maximum loadout is built at runtime, so it applies to existing kits immediately.

---

## Installation

1. Put `ActiveDuels-1.0.0.jar` in your server's `plugins/` folder.
2. Start the server (Java 8+; use Java 21 for 1.20.5-1.21.x and Java 25 for 26.x).
3. ActiveDuels creates `plugins/ActiveDuels/` and, on first start with no arenas, builds the default arena named `default` in the first world at `spawn + (512, 512)` (configurable).
4. Join and run `/ad` or `/ad <player>`.

To use a different world or location for the automatic arena, edit `plugins/ActiveDuels/config.yml` **before** first start, or afterwards run `/ad arena generate <name>` where you stand / delete `default` and generate a new one.

---

## Player guide

### Challenging someone

- `/ad <player>` - opens the **Choose a Kit** menu for that player.
- Pick one of the premade kits (page arrows appear when you have more than 21 kits), or choose:
  - **Bring My Own Inventory**: both players keep whatever they are carrying when the countdown starts.
  - **My Saved Kits**: pick a personal kit; both players receive a copy of it.
  - **Manage My Kits**: open your personal kit list.
- After picking a premade kit, the **Confirm Duel** screen has an **Enchanted Variant: ON/OFF** toggle and a **Send Duel Request** button.
- The target gets a chat message with `[✔ Accept]` and `[✖ Decline]` buttons. The equivalent commands are `/ad accept <player>` and `/ad deny <player>`.
- Requests expire after 60 seconds by default. `/ad cancel [player]` cancels outgoing requests.
- When accepted, both players are teleported to their arena spawns, frozen for a 3-2-1 countdown, then fight.
- In **Own Inventory** duels, own items are never lost: drops on death are suppressed and the pre-duel inventory is restored afterwards.
- A draw occurs only when the time limit expires with both fighters on exactly the same health.

### Chat buttons and shortcuts

- `/duels`, `/duels <player>`, `/duels accept ...` all work; `/ad`, `/duel` and `/activeduels` are aliases.
- Chat buttons run the normal commands (`/duels accept <player>`, `/duels deny <player>`, `/duels spectate <player>`, `/duels rematch <player>`) so they work even if a client ignores click events.

### Personal kits and the editor

- `/ad kit create <name>` - saves your **current inventory** (hotbar, main inventory, armour, offhand) as a personal kit and opens the editor. Names allow letters, numbers, `_` and `-`, up to 20 characters. Default limit: 9 kits per player.
- `/ad kit edit <name>` - opens the editor for an existing kit, or a blank editor for a new kit (created when you save).
- `/ad kit list` / `/ad kit delete <name>` - list or delete personal kits.
- `/ad kit` or **My Kits** in the GUI - left-click edits a kit, right-click deletes it (a confirmation screen opens). When opened from the kit picker during a challenge: left-click picks the kit, shift-left edits it, right-click deletes it.

**Editor layout (41 kit slots):**

| Slots | Meaning |
| --- | --- |
| 0-35 | Hotbar + main inventory (whatever order you like) |
| 36 | Boots |
| 37 | Leggings |
| 38 | Chestplate |
| 39 | Helmet |
| 40 | Offhand |
| 45 / 47 / 49 / 53 | Save & Close / Clear All / Help / Cancel |

**How to edit safely:**

1. Pick up an item from your own inventory. In the editor you can click your own inventory slots to take, split or rearrange items.
2. Left-click a kit slot to place the whole held stack, or right-click to place one item. It copies the item into the kit template.
3. Empty cursor + click a kit slot removes that slot from the template.
4. Save & Close, Cancel, Esc, quitting, or plugin shutdown all restore the exact inventory you had when the editor opened. Placing items into the kit never consumes them.
5. Kit items can never be taken out onto the cursor or into your inventory; shift-clicks, drags, double-clicks, hotbar swaps and pressing Q are blocked. This prevents kit-item duplication.

### Spectating

- `/ad spectate` - lists active duels in a GUI; click one to watch.
- `/ad spectate <participant>` - watch a specific duel. A clickable `[Spectate]` button is also broadcast when a duel starts.
- `/ad leave` - stop watching and return to where you were.
- Spectators are placed on the raised stone-brick gallery **outside** the red stained glass wall. The glass is a real physical wall; in addition, movement/teleport events block any registered spectator from crossing the glass radius and teleport them back to their last safe spot. This also stops flying/creative spectators from going over the top.
- If a non-participant walks or teleports into an active fighting circle, they are treated as a spectator and moved to the gallery.
- Spectators cannot damage, be damaged, break/place blocks, use buttons/chests, pick up or drop items, or interfere with the arena. They see the live boss bar and receive the duel result.
- Leaving or being teleported back to the arena without `/ad leave` is fine; `/ad leave` restores the exact pre-spectate location. If a spectator disconnects, they are returned to that location when they rejoin.

### Stats and rematches

- `/ad stats [player]` - wins, losses, win rate, current streak, best streak.
- `/ad top` or `/ad leaderboard` - top 10 GUI; console prints the top 10.
- After a duel the result message includes a clickable `[↻ Rematch]` button (valid for 5 minutes). Rematches reuse premade/own-inventory choices; for personal-kit duels use `/ad <player>` and pick the kit again.

---

## Admin / owner guide

All admin commands require `activeduels.admin` (default: OP). Console can run every command that does not need a player's position.

### First-time setup with the bundled arena

Nothing is required if you are happy with the defaults. On first enable with no arenas, ActiveDuels:

1. Picks the world from `default-arena.world` (empty = first world).
2. Uses `worldSpawn + (default-arena.offset-x, default-arena.offset-z)` (512, 512 by default).
3. Finds the surface height there. If the surface leaves fewer than 11 blocks above the world's minimum height, the floor is raised just enough that the full underlay fits. It clamps everything below the world ceiling, builds the arena, saves `default.adschem`, registers it as `default` (display name from config) and enables it.

The generated footprint is **43 × 43 blocks** including the gallery and wall (default template height 51: 11 underlay layers + floor + 40 wall; fewer underlay layers only when the world's minimum height is reached). The fighting circle is radius 15 (31 blocks across at its widest; about 30×30), with:

- **Fighting floor**: weighted composition of dirt, coarse dirt, stone, andesite, granite, cobblestone, mossy cobblestone, podzol and gravel; a polished-andesite/chiseled-stone-brick medallion at the centre and decorative stone rings at radii ~8 and ~13.
- **Underlay (below the floor)**: 10 diggable layers of mixed ground and stone materials (dirt, coarse dirt, cobblestone, mossy cobblestone, stone, andesite, granite, diorite, tuff, deepslate, deepslate bricks/tiles where the server has them), ending in a **solid bedrock layer** at the bottom (directly below the 10 layers whenever the world is tall enough). The underlay continues under the rim, glass, gallery and outer wall so nothing floats.
- **Obsidian border**: one block thick at radius 15-16.
- **Red stained glass barrier**: radius 16-17, from the gallery floor up to the top of the wall.
- **Spectator gallery**: radius 17-19.9, raised 2 blocks (top at `floorY + 2`, spectators stand at `floorY + 3`). Stone bricks, cracked stone bricks, mossy stone bricks, chiseled stone bricks, polished andesite, stone, bricks, andesite (deepslate bricks/tiles are used where available).
- **Outer wall**: radius 19.9-21, from floor to `floorY + wall-height - 1` (default 40). Stone brick/deepslate masonry with twelve evenly spaced vertical strips of sea lanterns and a polished/chiseled rim.

`wall-height` in `config.yml` controls the height. `/ad arena generate <name> <x> <y> <z> [wallHeight]` accepts 12-160 (clamped further by the world ceiling), and `floorY` must be above the world's minimum height.

**What fighters can and cannot break during a duel:**

- They can break and place anywhere inside the fighting circle (radius 15), from the block directly above the bedrock layer up to the build ceiling (`template top + 4`, capped by the world ceiling). That includes digging straight down through the floor and all 10 underlay layers.
- They can stand and fight on the bedrock layer, but the **bedrock layer itself is never breakable**. The obsidian rim, glass barrier plinth/glass, gallery, outer wall and everything outside the fighting circle are also protected. Trying to break one of those as a fighter shows a short protection message.
- The boundary check is cylindrical and follows fighters underground: it blocks moving or teleporting outside the circle at any depth, and only stops downward movement below the bedrock layer. Digging down no longer triggers the "cannot leave the fighting arena" message or teleports the player back.
- Every block broken or placed (including deep underground) is journaled and restored when the duel ends.
- Custom arenas saved from a selection (`/ad arena save`) keep the classic rule: the selection's bottom layer is the lowest breakable block.

### Lifesteal plugin integration

ActiveDuels detects lifesteal plugins at startup, lists them in `/ad integrations`, and protects fighters' hearts on duel deaths by default. Nothing needs to be installed or downloaded for this to work, and no lifesteal plugin is a hard dependency.

**Configuration (`config.yml`):**

```yaml
lifesteal:
  # false (default): duel deaths never take/give hearts and never eliminate or ban a fighter.
  # true: your lifesteal plugin handles duel deaths normally.
  count-duel-deaths: false
```

Run `/ad integrations` to see the detected plugin(s) and whether duel deaths are `BLOCKED` or `ALLOWED`. After changing the value, run `/ad reload` (no active duels). Existing `config.yml` files get this section appended automatically on first start.

**What happens when `count-duel-deaths: false` (recommended default):**

1. **A lethal hit ends the duel as a knockout.** ActiveDuels cancels the fatal damage before the player dies and finishes the duel one tick later (winner, stats, titles, restore all work exactly like a normal defeat). Because no death occurs, lifesteal plugins never receive a death event: the loser cannot lose a heart, cannot be eliminated or banned even at 1 heart, and the winner cannot steal a heart. A Totem of Undying in either hand still works and keeps the fight going; absorption hearts are taken into account.
2. **Plugin-forced real deaths are neutralised too.** If another plugin kills a fighter directly (for example `setHealth(0)` or a command that bypasses damage), the normal `PlayerDeathEvent` path runs. ActiveDuels then:
   - cancels **LifeStealZ**'s own death events (`ZPlayerPvPDeathEvent`, `ZPlayerNaturalDeathEvent`, `ZPlayerEliminationEvent`) while the victim is in a duel, so LifeStealZ never removes/gives hearts, drops heart items or eliminates the player;
   - captures each fighter's **SimpleLifesteal** heart balance at duel start and restores it through SimpleLifesteal's data API after the duel if it changed;
   - restores both fighters' **max-health attribute** (base value and modifiers) from the pre-duel snapshot one tick after the duel ends, with two delayed re-checks for plugins that update hearts on a later tick. This undoes heart loss/gain for every plugin that uses the max-health heart system.
3. **When `count-duel-deaths: true`** the knockout interception is disabled, life/heart values are not rolled back, and the installed lifesteal plugin handles the real death normally (loser loses a heart, winner steals one, elimination rules apply).

**Supported and tested plugins:**

| Plugin | Type | How ActiveDuels integrates |
| --- | --- | --- |
| **LifeStealZ** (ZetaPlugins, v2.21.1) | Free, open source (Modrinth/Hangar) | **Tested end-to-end on Paper 1.21.11**: its three death events are cancelled while the victim is in a duel, plus knockout and max-health restore. At 1 heart a fighter is not eliminated or banned. With `count-duel-deaths: true` LifeStealZ transfers the heart normally (verified 10 -> 11 / 10 -> 9 hearts and 22 / 18 max health) |
| **SimpleLifesteal** (Jelly-Pudding, v2.0 tested on 1.21.11) | Free, open source (Hangar/GitHub) | **Tested end-to-end on Paper 1.21.11**: knockout prevents death; for forced real deaths the heart balance is captured at duel start and restored through its `PlayerDataManager#setPlayerHearts` API after the duel (verified 10 / 10 hearts kept, max health 20 / 20) |
| **LifeSteal** (TheSuperFluffyCat, aka DieSuperKatze) | Free, open source (Modrinth/SpigotMC) | Changes max health directly on `PlayerDeathEvent`: covered by knockout + max-health snapshot restore |
| **LifeSteal SMP Plugin** (harsh_op / WhoHarsh) | Premium / paid (SpigotMC) | Closed source; changes hearts through max health on death: covered by knockout + max-health snapshot restore |
| **LifestealCore** (Norska Development) | Premium / paid (BuiltByBit) | Closed source; covered by knockout + max-health snapshot restore |
| **LifestealX** (ZenCraft) | Premium (SpigotMC, 1.21-26.3) | Closed source; covered by knockout + max-health snapshot restore |
| **UltimateLifeSteal** (getinfor) | Free (Paper 1.21.1+, SpigotMC) | Has cancellable heart events; covered by knockout + max-health snapshot restore |
| **LifestealSMP** (Modrinth), **MythicLifesteal** (Modrinth), **Tovek Lifesteal** (Modrinth), **Lifesteal Plugin** by Rinth and other free/paid lifesteal plugins | Free / paid | Any plugin that stores hearts as the max-health attribute is covered by knockout + max-health snapshot restore. Plugins with their own database get the best result from plugin-specific hooks (LifeStealZ, SimpleLifesteal) or from the knockout path, which prevents real deaths entirely |
| Any other lifesteal plugin | Free or paid | Detected automatically when its plugin name contains `lifesteal`, `soulsteal` or `heartsteal` (or is named `lsmp` / `ls-smp`); protected by the knockout + max-health restore even if no plugin-specific hook exists |

> **Note:** if you run a closed-source lifesteal plugin that keeps hearts in its own database (not the max-health attribute) and another plugin force-kills a 1-heart fighter without dealing damage, that plugin's own elimination logic can still run; normal duel hits and all damage-based deaths are always knockouts and never reach any lifesteal plugin. If you use two lifesteal plugins at once and set `count-duel-deaths: true`, both will apply their own heart changes.

### Building your own arena (no WorldEdit needed)

**Option A: let ActiveDuels build the round arena, then customize it**

1. Stand where you want the centre of the floor; `/ad arena generate myarena`. (Console: `/ad arena generate myarena <x> <floorY> <z> [wallHeight]`; `floorY` is the Y of the top floor block, so fighters stand at `floorY + 1`.)
2. Visit it with `/ad arena tp myarena [1|2|spectator]`.
3. While no duel is running there, admins can freely break/place blocks in an enabled arena. Reshape it however you like.
4. `/ad arena resave myarena` recaptures the arena's original 43×43 template box into `schematics/myarena.adschem`.
5. If you move the floor centre or change the playable area: stand on the new floor centre and run `/ad arena setcenter myarena`; adjust with `/ad arena setradius myarena <fight> <spectate> [glass]`.
6. `/ad arena setspawn myarena 1`, `/ad arena setspawn myarena 2`, `/ad arena setspawn myarena spectator` while standing at each desired spot (position + facing are saved).

**Option B: turn an existing build or schematic-shaped area into an arena**

1. `/ad arena wand` (or `/ad arena pos1` / `/ad arena pos2` at the block you are looking at). Left-click a block with the wand = corner 1, right-click = corner 2.
2. `/ad arena save myarena [display name...]` captures the cuboid as `myarena.adschem` and registers it. Initial centre is the selection's horizontal middle at `minY`; initial fight/spectate radii are estimated from the selection width; default spawns are placed north/south of centre; the spectator spawn is east of centre.
3. Fine-tune:
   - Stand on the arena floor centre and `/ad arena setcenter myarena` (sets centre X/Z and floor Y = the block you are standing on).
   - Stand where fighters/spectators should appear and run `/ad arena setspawn myarena 1|2|spectator`.
   - `/ad arena setradius myarena <fight> <spectate> [glass]` - `fight` is the radius fighters may not leave, `spectate` is the outer protected/spectator boundary, optional `glass` is the radius of an inner barrier (spectators cannot cross inside `glass + 0.3`). Use `0` or omit `glass` if your build has no glass ring.
4. `/ad arena tp myarena` to inspect it.

Notes for custom arenas:

- Place your two fighter spawns **inside** `fight` radius, and the spectator spawn **outside** `glass`/`fight` and inside `spectate` radius.
- Movement is constrained by radius, not by your wall shape. If your arena is not circular, pick radii that keep fighters inside it.
- A re-save captures the stored template box (`template.min-*` + `template.size-*`). If you expand beyond the original selection, save the larger build as a new arena.
- `.adschem` files store block states and a plain-material fallback. They do **not** store block-entity contents (chests/signs come back empty/default). Use `/ad arena paste <name> [x y z]` to paste a template at its stored origin (reset) or at explicit coordinates in the arena's world. Pasted blocks don't run physics.

### Multiple arenas

- `/ad arena list`, `/ad arena info <name>`, `/ad arena enable|disable <name>`, `/ad arena delete <name>` (deleting removes the registry entry and `.adschem`, **not** the blocks in the world).
- Each duel takes one free enabled arena; with more enabled arenas, more duels can run at once. Target a specific arena by disabling others or deleting extras.
- Disabled arenas are not protected by the plugin, so you can also disable → edit → enable if you prefer.
- Explosions, fire spread, liquid flow, pistons and mob/entity block changes are always blocked inside protected arena footprints, except that block changes/explosions inside an active fighting circle during a duel are recorded and rolled back.

### Premade kit management

The six starter kits are seeded on first start and stored in `kits.yml`. They remain fully editable and deletable.

| Command | What it does |
| --- | --- |
| `/ad kitadmin list` | Lists premade kits with item counts and icons |
| `/ad kitadmin preview <id> [true\|false]` | Prints every slot, material and (if `true`) every enchantment at max level, useful to verify version-specific results |
| `/ad kitadmin create <id> <display name...>` | Creates an empty premade kit and opens the editor (players) |
| `/ad kitadmin edit <id>` | Opens the premade kit editor (Save & Close on slot 45) |
| `/ad kitadmin icon <id>` | Uses the item in your main hand as the kit's GUI icon |
| `/ad kitadmin rename <id> <display name...>` | Changes the coloured display name |
| `/ad kitadmin describe <id> <description...>` | Changes the kit description shown in GUIs |
| `/ad kitadmin setinv <id>` | Replaces kit contents with your current inventory |
| `/ad kitadmin delete <id>` | Deletes the premade kit |

To mirror a kit from another plugin (Essentials, CMI, etc.) without any dependency: equip it on yourself, `/ad kitadmin create <id> <name>`, then `/ad kitadmin setinv <id>` (or use the editor). Custom kits can include any items, including maces, bows, potions, blocks, end crystals, etc.; the enchanted toggle applies all compatible enchantments to whatever items the kit contains, and only items the server actually has are applied. The starter six are intentionally ladder-style gear (armour + sword/pickaxe/axe/spear). Popular duel archetypes such as Sword, Axe, SMP, Mace, Spear, UHC, Pot and Crystal can be added the same way.

### Editing generated files

| File / folder | Purpose |
| --- | --- |
| `config.yml` | Settings, default-arena options and the `lifesteal` section |
| `messages.yml` | Every player-facing message and GUI label (supports `&` colour codes and `{0}`, `{1}` placeholders) |
| `kits.yml` | Premade kits + all players' personal kits (Bukkit ItemStack YAML) |
| `arenas.yml` | Arena registry: world, centre/floor, radii, spawns, template bounds, enabled flag |
| `schematics/<name>.adschem` | Gzipped ActiveDuels schematic templates |
| `stats.yml` | Wins/losses/streaks per UUID |

`/ad reload` reloads config, messages, kits, stats and arenas. It is refused while a duel is active. Back up the folder before hand-editing YAML.

---

## Command reference

Main command: `/duels` (aliases: `/ad`, `/activeduels`, `/duel`).

| Command | Who | Description |
| --- | --- | --- |
| `/ad` | Player | Main menu (stats, start duel, requests, kits, spectate, leaderboard, help) |
| `/ad <player>` | Player | Open kit selection to challenge an online player |
| `/ad accept [player]` | Player | Accept a request (player optional if exactly one pending) |
| `/ad deny [player]` / `/ad decline [player]` | Player | Decline a request |
| `/ad cancel [player]` | Player | Cancel one or all outgoing requests |
| `/ad requests` | Player | Incoming request inbox GUI (left-click accept, right-click decline) |
| `/ad spectate [player]` | Player | Open the live-duel list or spectate a participant's duel |
| `/ad leave` | Player | Stop spectating and return |
| `/ad forfeit` | Player | Concede your active duel |
| `/ad stats [player]` | Anyone | Show duel statistics |
| `/ad top` / `/ad leaderboard` | Anyone | Top 10 GUI (players) or console list |
| `/ad rematch [player]` | Player | Send a rematch request for your last duel |
| `/ad kit list` | Player | List personal kits |
| `/ad kit create <name>` | Player | Save current inventory as a personal kit and open the editor |
| `/ad kit edit <name>` | Player | Open the editor for an existing or new personal kit |
| `/ad kit delete <name>` | Player | Delete a personal kit |
| `/ad help` | Anyone | Player command help |
| `/ad integrations` (alias `/ad hooks`) | Anyone | Show detected lifesteal plugin(s) and whether duel deaths are `BLOCKED` or `ALLOWED` |
| `/ad admin` | Admin | Admin command overview |
| `/ad reload` | Admin | Reload configuration, messages, kits, stats and arenas (no active duels) |
| `/ad arena ...` | Admin | Arena toolkit (below) |
| `/ad kitadmin ...` (alias `/ad premade ...`) | Admin | Premade kit toolkit (below) |

### `/ad arena` subcommands

| Command | Description |
| --- | --- |
| `list` | List arenas |
| `info <name>` | Show centre, floor, radii, bedrock floor Y / diggable minimum Y, spawns, template volume/size |
| `generate <name>` | Player: build the bundled round arena centred where you stand (floor = block below your feet). Console/player: `generate <name> <x> <floorY> <z> [wallHeight]` |
| `wand` | Give the selection wand (left-click corner 1, right-click corner 2) |
| `pos1` / `pos2` | Set a corner at your targeted block (or the block you stand in if none within 8 blocks) |
| `save <name> [display name...]` | Save the current selection cuboid as a new custom arena |
| `resave <name>` | Recapture the stored template box after editing (no active duel in that arena) |
| `paste <name> [x y z]` | Paste the saved `.adschem` at its stored origin or at explicit coordinates (arena's world) |
| `setcenter <name>` | Set centre X/Z and floor Y from where you stand on the floor |
| `setspawn <name> <1|2|spectator>` | Set a spawn point + facing from your current position |
| `setradius <name> <fight> <spectate> [glass]` | Set fighting boundary, outer spectator boundary and optional glass radius |
| `tp <name> [1|2|spectator]` | Teleport to a spawn/set the gallery (default spectator) |
| `enable <name>` / `disable <name>` | Toggle availability and protection |
| `delete <name>` | Unregister arena and delete its schematic file (world blocks stay) |

### `/ad kitadmin` subcommands

`list`, `preview <id> [true|false]`, `create <id> <display name...>`, `edit <id>`, `icon <id>`, `rename <id> <display name...>`, `describe <id> <description...>`, `setinv <id>`, `delete <id>`.

### Permissions

| Node | Default | Grants |
| --- | --- | --- |
| `activeduels.use` | all players | Hub, challenges, accepting/declining, forfeits, stats, rematch |
| `activeduels.spectate` | all players | `/ad spectate` |
| `activeduels.kits` | all players | Personal kit list/create/edit/delete |
| `activeduels.admin` | OP | `/ad arena ...`, `/ad kitadmin ...`, `/ad reload`, idle-arena editing bypass |

Tab completion covers subcommands, online players, incoming request senders, active duel participants, personal kit names, premade kit ids and arena names.

---

## Configuration reference (`config.yml`)

| Key | Default | Meaning |
| --- | --- | --- |
| `settings.request-expire-seconds` | 60 | Request lifetime (minimum 5) |
| `settings.countdown-seconds` | 3 | Countdown length (0-10) |
| `settings.duel-time-limit-seconds` | 600 | Duel time limit; higher health wins, equal health = draw |
| `settings.announce-duels` | true | Broadcast start (clickable Spectate button) and results |
| `settings.allow-block-changes` | true | Allow fighters to break/place inside the fighting circle (journaled + rolled back) |
| `settings.custom-kits-per-player` | 9 | Personal kit limit (1-45) |
| `settings.max-schematic-volume` | 500000 | Maximum selection volume for `/ad arena save` |
| `settings.boss-bar` | true | Show countdown/timer boss bar |
| `lifesteal.count-duel-deaths` | false | `false`: duel deaths never take/give hearts and never eliminate/ban (knockout + hooks). `true`: your lifesteal plugin handles duel deaths normally |
| `default-arena.auto-create` | true | Auto-build default arena on first start with no arenas |
| `default-arena.world` | `''` | World name; empty = first world |
| `default-arena.offset-x` / `offset-z` | 512 / 512 | Offset from that world's spawn |
| `default-arena.wall-height` | 40 | Outer wall / glass height |
| `default-arena.name` | `default` | Registry name |
| `default-arena.display-name` | `&c&lColosseum` | Name shown in GUIs/messages |

Duel mechanics that are fixed by design: the countdown freeze is enforced by cancelling movement, and walking/running speed is **never modified** (so fighters keep vanilla speed; the old half-speed bug from calling `setWalkSpeed(0.1F)` on modern servers is gone); fighters are set to Survival and flight is disabled for the duel; health/food are reset for the fight; potion effects are cleared and restored; death drops and death messages are suppressed inside duels; Ender Pearl/Chorus Fruit teleports outside the circle are cancelled. A fighter may dig down to the bedrock layer but cannot leave the cylinder, break the bedrock, rim, glass or wall, or build above the ceiling.

---

## How it works (technical notes)

- **Entry point:** `com.chiragwastaken.activeduels.ActiveDuelsPlugin`.
- **Managers:** `KitManager`, `ArenaManager`, `DuelManager`, `RequestManager`, `StatsManager`, `LifestealHook` (`hook` package).
- **GUIs:** every menu implements `InventoryHolder`; `MenuListener` routes clicks only for the owning viewer, cancels drags and invokes per-menu logic. New screens open on the next tick to avoid inventory desync.
- **Kit engine (`KitManager`):** explicit vanilla enchantment key sets per item family guarantee the maximum loadout including mutually exclusive enchants (Sharpness + Smite + Bane, all four Protection types, Depth Strider + Frost Walker, Fortune + Silk Touch) and apply the full armor family to every armor piece. A registry pass adds only `minecraft:`-namespace enchantments that `canEnchantItem()` accepts (future vanilla enchants); custom enchantments and curses outside the explicit lists are skipped; `addEnchant(..., true)` allows conflicts; every level comes from `getMaxLevel()`. Non-gear items return no keys and are left unenchanted. `premade-schema: 2` in `kits.yml` drives the 16 cobblestone + 4 golden apples starter supply migration.
- **Speed fix:** v1.0.0 called `player.setWalkSpeed(0.1F)` at fight start. On 1.16+ Spigot that sets the movement-speed attribute to 0.05 (half of vanilla 0.1), so fighters moved at half speed. ActiveDuels no longer touches walk speed on countdown/start; the countdown freeze cancels movement instead, and `PlayerSnapshot` only restores walk/fly speed when it was read successfully.
- **Arena underlay + boundaries (`DefaultArenaBuilder`, `Arena`, `ArenaManager`):** the generator places up to 10 mixed underlay layers and a bedrock layer under every arena column; `Arena#getBedrockY()` / `getBreakMinY()` drive `isFightZoneBlock()` and the movement boundary. `generated` and `bedrock-y` are persisted in `arenas.yml`; legacy bundled arenas without them are detected by shape, upgraded in place (underlay only, below the existing floor) and re-saved as `.adschem`.
- **Arena templates (`Schematic`):** custom `ADS1` GZIP format: magic, version, name, author, timestamp, dimensions, palette of `(blockDataString, fallbackMaterial)` and a flat int index array. Pasting tries the full state string, then the namespaced fallback, then the bare material.
- **Rollback:** `BlockBreakEvent` records `block.getState()`, `BlockPlaceEvent` records `getBlockReplacedState()`, bucket placement records the target `getState()`, explosions record each affected block; the journal is replayed in reverse with `BlockState.update(true, false)`. Items/projectiles/XP orbs left in the circle are removed (including deep underground).
- **Duel lifecycle:** countdown task runs once per second. With `lifesteal.count-duel-deaths: false` a lethal `EntityDamageEvent` is cancelled at MONITOR (unless the fighter holds a Totem of Undying) and `handleLethalDamage` finishes the duel as a knockout one tick later; a real death (for example forced by another plugin) goes through `handleDeath` and also calls `finishDuel` one tick later. `finishDuel` rolls back blocks, calls `LifestealHook#onDuelFinished`, calls `Player.spigot().respawn()` only if the player is dead, restores the snapshot (including the max-health attribute under the default config), reapplies max health shortly after if a lifesteal plugin is installed, applies titles/sounds/chat and records stats. Quit handling restores the snapshot before the server saves player data, then awards the opponent the win. Disable/shutdown stops all duels without recording stats.
- **Lifesteal hooks (`LifestealHook`):** detects plugins at runtime by name, registers dynamic LOWEST-priority listeners for LifeStealZ's death events, captures/restores SimpleLifesteal hearts through its `PlayerDataManager` (accessed with a Java 9+ `MethodHandles.privateLookupIn` lookup because plain reflection on the plugin main class fails when its optional ChromaTag dependency is absent), and exposes the state via `/ad integrations`. Everything is reflective and guarded, so no lifesteal plugin is a compile-time or runtime dependency.
- **Boss bar / titles / sounds:** `Bukkit.createBossBar` (1.9+), `Player#sendTitle` (1.11+), sound names through `Player#playSound(Location, String, float, float)` (no `Sound` enum references).

### Known limitations

- Folia is not supported.
- No upstream `.schem`/`.schematic` importer; the bundled `.adschem` format is used. Block-entity contents are not stored in templates.
- Arena boundary logic is cylindrical (radius-based); irregular non-circular builds need radii chosen to fit.
- Water/lava flow, fire spread/ignition, pistons, block fading/forming and mob/entity block changes are cancelled inside protected arena footprints (even for admins), except explosion/block changes by fighters inside the active fighting circle. Use `/setblock`/other build tools for decorative liquids/fire.
- Selection volumes are capped by `settings.max-schematic-volume` for `save`; `resave` allows up to the larger of that value and 500,000 blocks.
- Messages are English only by default; translate `messages.yml` if needed.
- No PlaceholderAPI/scoreboard/sidebar integration is included.
- Lifesteal integration: normal duel deaths are always knockouts when `count-duel-deaths: false`, so they never reach any lifesteal plugin. For plugin-forced real deaths that bypass damage, LifeStealZ's events are cancelled, SimpleLifesteal's stored hearts are restored, and every max-health-based plugin is rolled back for both fighters. A closed-source plugin that keeps hearts in its own database (not max health) could still run its own elimination logic if another plugin force-kills a 1-heart fighter that way; set `count-duel-deaths: true` only if you want lifesteal to apply to duel deaths.
- Custom arenas saved from a selection do not get an automatic underlay/bedrock layer; use `/ad arena generate` for the bundled arena with the diggable 10-layer + bedrock underground.
- 26.4.1 was tested on Paper's BETA channel (the latest 26.4.x build available at release time); 26.3 is the latest STABLE build tested.

---

## Building from source

Requirements: JDK 21+ and Maven 3.9+ (the compiler targets Java 8 bytecode).

```bash
mvn -B clean package
# -> target/ActiveDuels-1.1.0.jar
```

The Spigot API 1.13.2 dependency is `provided`; nothing is shaded. The GitHub Actions workflow in `.github/workflows/build.yml` builds the JAR and uploads it as a workflow artifact on every push, pull request and `v*` tag. Releases are published explicitly with the GitHub CLI.

### Tests

`tests/e2e/` contains the real-server Mineflayer bots and the RCON smoke helper used to verify every server version listed above. See [`tests/e2e/README.md`](tests/e2e/README.md) for setup and exactly what each script covers.

Summary of what was exercised on real Paper servers for v1.1.0:

- **1.13.2 / 1.16.5:** full two/three-bot duel flow, server-version fallbacks, Ladder enchanted gear, countdown, fighter boundary, death + restoration + stats, BYOK, spectator teleport/leave/auto-return, block break + rollback, forfeit; legacy `default` arena upgraded in place with the 10-layer underlay and a bedrock floor (bedrock Y=52 on 1.13.2, Y=51 on 1.16.5); `kits.yml` migration.
- **1.20.6:** same gameplay flow (GUI button clicks, request, accept, enchanted kit, death, stats, BYOK, spectator, block break, rollback, forfeit); legacy arena upgraded.
- **1.21.11:** everything above plus personal kit editor safety and inventory return, custom kit selection and challenge, admin kit create/edit/icon/list/delete, arena generation/info/setradius/resave/delete, selection wand + save custom arena, kit editor cancel, fighter disconnect win, quitter reconnect inventory/location, spectator quit/rejoin return, leaderboard GUI.
- **1.21.11 fixes suite (`e2e_fixes.js`):** movement speed stays at vanilla 0.1 during countdown and active duel (was 0.05), countdown still freezes players; 16 cobblestone + 4 golden apples in every kit and never enchanted; enchanted Ladder gear has sword 10 / pickaxe 6 / axe 12 / spear 10 / every armor piece 16 vanilla enchants and zero potion effects; lethal player hit ends the duel as a knockout with 20/20 max health and no death screen; forced real `PlayerDeathEvent` leaves both at 20/20 even though MockLifesteal changed max health; `count-duel-deaths: true` lets MockLifesteal apply (22/18); `/ad integrations`; newly generated arena at Y=30 has 10 mixed layers (Y=29..20) over bedrock at Y=19; a fighter digs 4 layers down with a diamond pickaxe, drops with the hole to Y=27, falls to the bedrock at Y=20, cannot break bedrock or a rim block, gets the protection message, and the 4 dug layers roll back after forfeit.
- **1.21.11 real LifeStealZ 2.21.1 suite (`e2e_lifestealz.js`):** 10 hearts per player; knockout with a lethal player hit leaves LifeStealZ hearts at 10/10; forced real death leaves hearts at 10/10 (LifeStealZ's `ZPlayerNaturalDeathEvent` cancelled, then max health restored); a fighter at 1 heart is not eliminated or banned by a duel knockout; with `count-duel-deaths: true` LifeStealZ transfers a heart (11/9 hearts, 22/18 max health); cleanup back to 10/10 and BLOCKED.
- **1.21.11 real SimpleLifesteal 2.0 suite (`e2e_simplelifesteal.js`):** knockout leaves 10/10 hearts; forced real death (SimpleLifesteal removes/gives a heart) is restored through its data API to 10/10 hearts and 20/20 max health.
- **26.3 / 26.4.1:** boot, runtime-content detection, default arena generation/upgrade, RCON arena generate/info/resave/paste/delete, reload, `/ad integrations`, and `/ad kitadmin preview` for Ladder/Copper/Netherite including every vanilla enchantment name (armor 16, Lunge III, supplies unenchanted).

---

## Contributors

- [@chiragwastaken](https://github.com/chiragwastaken): creator, lead developer and repository owner
- [@chirag-gamer](https://github.com/chirag-gamer): main contributor and co-maintainer

See [CONTRIBUTORS.md](CONTRIBUTORS.md).

## Release

- **v1.1.0:** [github.com/chiragwastaken/active-duels/releases/tag/v1.1.0](https://github.com/chiragwastaken/active-duels/releases/tag/v1.1.0): `ActiveDuels-1.1.0.jar` + `.sha256`.
  - Vanilla walking/running speed fixed (no more half-speed after the countdown)
  - Fighters can dig through the floor and 10 underlay layers down to a bedrock floor; rim, glass, wall and bedrock stay protected
  - Starter kits include 16 cobblestone + 4 golden apples; existing kits and arenas upgrade automatically
  - Enchanted variant applies every vanilla enchantment for every gear type at max level (armor 16 each), never custom enchantments or potion effects
  - Lifesteal integration with `lifesteal.count-duel-deaths` (default `false`: duel deaths never take/give hearts or eliminate fighters), real hooks for LifeStealZ and SimpleLifesteal, and `/ad integrations`
- **v1.0.0:** [github.com/chiragwastaken/active-duels/releases/tag/v1.0.0](https://github.com/chiragwastaken/active-duels/releases/tag/v1.0.0): `ActiveDuels-1.0.0.jar` + `.sha256`.
- License: [MIT](LICENSE).
