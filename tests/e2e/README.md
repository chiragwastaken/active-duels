# ActiveDuels end-to-end tests

These are the real-server bots used while developing ActiveDuels. They drive actual Minecraft
clients (Mineflayer) against a locally running Paper server over the offline-mode protocol: opening
GUIs, clicking kit buttons, accepting requests, fighting, dying, disconnecting, spectating and
digging arena blocks.

## Requirements

- Node.js 20+
- `npm install` inside this folder
- A Paper test server on `127.0.0.1:25565`, offline mode, `difficulty=peaceful`
- `ops.json` with `Alice`, `Bob` and `Cara` at permission level 4 (see `ops.json` here)
- ActiveDuels jar in the server's `plugins/` folder
- RCON enabled on port `25575` with password `active` (used by `rcon.js` for 26.x smoke tests)
- A clean `plugins/ActiveDuels` folder and empty player inventories before a run

## Scripts

| Script | Server version | What it covers |
| --- | --- | --- |
| `node e2e_core.js 1.21.11` | Paper 1.21.11 | Hub GUI, kit selector, enchanted toggle, requests, countdown, frozen start, enchanted Ladder gear + Lunge, arena block checks, fighter teleport boundary, death handling/restore/stats, Own Inventory duel, spectator gallery + glass barrier, `/ad leave`, block-break rollback, forfeit, auto spectator return, leaderboard GUI |
| `node e2e_kits_admin.js` | Paper 1.21.11 | Personal kit creation from inventory, safe editor (place/remove/shift-click guard/inventory returned), custom kit challenge, custom kit applied to both fighters, inventory restore, kit deletion, `kitadmin` create/rename/describe/icon/list/delete, GUI pickup of admin kit, arena generate/info/duplicate guard/tp/block check/setradius/resave/delete, selection wand + pos1/pos2 + selection save |
| `node e2e_quit.js` | Paper 1.21.11 | Closing kit editor without saving returns items and creates no kit, fighter disconnect during BYOK duel (opponent wins, quitter keeps own items/location on reconnect), spectator disconnect + rejoin return |
| `node e2e_cross.js <version>` | 1.13.2, 1.16.5, 1.20.6, 1.21.11 | Hub GUI, version-specific kit fallbacks, enchanted Ladder duel, arena blocks, teleport boundary, death/restore/stats, BYOK + spectator + block rollback + forfeit. Arena coordinates are discovered from `/ad arena info default` |

`e2e_core.js`, `e2e_kits_admin.js` and `e2e_quit.js` are calibrated for the test world used during
development: a flat world where Paper generated the default arena with its floor at `Y=-61` and
centre block at `512, 512` (first world spawn around 0, 0; default offset 512). `e2e_cross.js` is
fully dynamic. If your test world has a different surface height, adjust the `env` values at the top
of those scripts or run Paper with a flat world at that height.

The 1.20.6 Mineflayer build has known item-NBT parsing issues (armor trim strings), so three
tooltip-text assertions in `e2e_cross.js` may report false failures on 1.20.6 even though the
server-side click and duel flow succeeds.

## 26.x smoke tests

Mineflayer does not speak the 26.x protocol yet. For Paper 26.3/26.4.1 we used `rcon.js` instead:

```bash
node rcon.js "ad kitadmin preview ladder true" "ad kitadmin preview copper true" \
  "ad arena generate rcontest 600 79 600 24" "ad arena info rcontest" \
  "ad arena resave rcontest" "ad arena paste rcontest" "ad arena delete rcontest" "ad reload"
```

This verifies plugin boot, default arena generation, the enchantment engine (including Lunge III,
copper and netherite gear), schematic capture/paste and config reload on the newest servers.
