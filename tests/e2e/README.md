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
- A fresh `stats.yml` (delete it before `e2e_cross.js`, which expects a first win)

Most tests copy the scripts into a folder that has `node_modules` installed (for example
`tests/e2e` itself after `npm install`, then `node e2e_core.js 1.21.11`).

## Scripts

| Script | Server version | What it covers |
| --- | --- | --- |
| `node e2e_core.js 1.21.11` | Paper 1.21.11 | Hub GUI, kit selector, enchanted toggle, requests, countdown, frozen start, enchanted Ladder gear + Lunge, arena block checks, fighter teleport boundary, death handling/restore/stats, Own Inventory duel, spectator gallery + glass barrier, `/ad leave`, block-break rollback, forfeit, auto spectator return, leaderboard GUI |
| `node e2e_kits_admin.js` | Paper 1.21.11 | Personal kit creation from inventory, safe editor (place/remove/shift-click guard/inventory returned), custom kit challenge, custom kit applied to both fighters, inventory restore, kit deletion, `kitadmin` create/rename/describe/icon/list/delete, GUI pickup of admin kit, arena generate/info/duplicate guard/tp/block check/setradius/resave/delete, selection wand + pos1/pos2 + selection save |
| `node e2e_quit.js` | Paper 1.21.11 | Closing kit editor without saving returns items and creates no kit, fighter disconnect during BYOK duel (opponent wins, quitter keeps own items/location on reconnect), spectator disconnect + rejoin return |
| `node e2e_fixes.js 1.21.11` | Paper 1.21.11 + `mock-lifesteal` | v1.1.0 regression suite: vanilla movement speed during countdown/active duel (not 0.05), countdown freeze, 16 cobblestone + 4 golden apples per kit (never enchanted), maximum vanilla enchant counts per item (armor 16 each, sword 10, pickaxe 6, axe 12, spear 10 + Lunge), no potion effects, lethal-hit knockout, forced real-death max-health safety net, `/ad integrations`, `lifesteal.count-duel-deaths: true` toggle, freshly generated arena underlay (10 mixed layers + bedrock), digging down 4 layers and dropping with the hole, standing on bedrock, bedrock/rim protection, rollback of dug layers, movement speed restored |
| `node e2e_lifestealz.js` | Paper 1.21.11 + LifeStealZ 2.21.1 + `mock-lifesteal` | Real LifeStealZ integration (10 hearts each): knockout leaves hearts unchanged, forced real death is neutralised (LifeStealZ events cancelled + max health restored), 1-heart fighter is not eliminated/banned, `count-duel-deaths: true` lets LifeStealZ transfer a heart (11/9 hearts, 22/18 max health), cleanup |
| `node e2e_simplelifesteal.js` | Paper 1.21.11 + SimpleLifesteal 2.0 + `mock-lifesteal` | Real SimpleLifesteal integration: knockout leaves 10/10 hearts, forced real death heart loss/gain is restored to 10/10 hearts and 20/20 max health through its API hook |
| `node e2e_cross.js <version>` | 1.13.2, 1.16.5, 1.20.6, 1.21.11 | Hub GUI, version-specific kit fallbacks, enchanted Ladder duel, arena blocks (including migrated default arenas), teleport boundary, death/restore/stats, BYOK + spectator + block rollback + forfeit. Arena coordinates are discovered from `/ad arena info default` |

`e2e_core.js`, `e2e_kits_admin.js` and `e2e_quit.js` are calibrated for the test world used during
development: a flat world where Paper generated the default arena with its floor at `Y=-61` and
centre block at `512, 512` (first world spawn around 0, 0; default offset 512). Arenas created by
older versions are upgraded in place on first start, keeping their floor at `Y=-61` (the flat world
only has room for two mixed layers plus bedrock at `Y=-64`). `e2e_cross.js` is fully dynamic. If
your test world has a different surface height, adjust the `env` values at the top of the calibrated
scripts or run Paper with a flat world at that height.

Older Mineflayer builds can parse 1.20.6/1.21 item components differently. `plainName()` in
`e2e_cross.js` handles both the old `customName` shape and the newer `text.value` / `extra.value.value`
shape, so the confirm-GUI tooltip assertions pass on 1.13.2, 1.16.5, 1.20.6 and 1.21.11 with the
Mineflayer version used for v1.1.0 testing. If you use a different Mineflayer build and see empty GUI
item names, update that helper (the server-side clicks and duel flow still succeed).

## Lifesteal suites (`e2e_fixes.js`, `e2e_lifestealz.js`, `e2e_simplelifesteal.js`)

- Set `AD_CONFIG` to the full path of the test server's `plugins/ActiveDuels/config.yml`; the suites
  toggle `lifesteal.count-duel-deaths` in that file and run `/ad reload`.
- Build `mock-lifesteal` (see [`mock-lifesteal/README.md`](mock-lifesteal/README.md)) and drop the JAR
  into the test server's `plugins/` folder. It simulates a lifesteal plugin that changes max health on
  `PlayerDeathEvent` and adds `/mockls kill <victim>` / `/mockls killpvp <victim> <killer>` to force
  real deaths that bypass `EntityDamageEvent` (normal `/kill` and `/damage` hits are knockouts).
- For `e2e_lifestealz.js` also download LifeStealZ 2.21.1 (`lifestealz-2.21.1.jar`) from Modrinth
  into `plugins/`, start once so its default config is created, then run the suite. `e2e_fixes.js`
  expects the current `config.yml` to contain `count-duel-deaths: false` (older configs get the
  `lifesteal` section appended automatically on first start with v1.1.0).
- For `e2e_simplelifesteal.js` use a Paper 1.21.11-compatible SimpleLifesteal jar (v2.0 from the
  GitHub releases) with fresh plugin data; both players start at 10 hearts.

## Auto-update tests (`update-feed.js`)

The updater is tested without touching the real GitHub release by pointing a test server's
`auto-update.feed-url` at `update-feed.js`:

1. Build a newer test plugin JAR (for example copy the project to a temp folder, set the Maven
   project version to `9.9.9`, run `mvn -B clean package`, and use
   `target/ActiveDuels-9.9.9.jar`). The updater checks that the JAR's `plugin.yml` name is
   ActiveDuels and its version matches the release tag.
2. Start the feed:
   `FEED_PORT=8765 FEED_TAG=v9.9.9 FEED_JAR=/path/to/ActiveDuels-9.9.9.jar node update-feed.js`.
   Add `FEED_BAD_SHA=1` for the checksum-rejection test. The feed serves the GitHub Releases
   JSON shape with `digest` and a companion `.sha256` asset.
3. In the test server's `plugins/ActiveDuels/config.yml` set
   `auto-update.feed-url: 'http://127.0.0.1:8765/releases/latest'` and use one of the modes:
   - `mode: on-stop`: start the server with an older ActiveDuels JAR, wait for
     `[Updater] Downloaded and verified update v9.9.9`, check `/ad update status` shows
     `staged`, stop normally, verify the original `plugins/ActiveDuels-<old>.jar` hash now
     equals the test JAR, files exist in `plugins/ActiveDuels/update/` (`installer.log`,
     `last-install.txt`, `backup/`), then start again and confirm `ActiveDuels v9.9.9 enabled`.
   - `mode: restart` with no players online: start the server and wait; the updater installs
     immediately, replaces the original JAR, relaunches the same Java command and the log
     shows `ActiveDuels v9.9.9 enabled` under a new Java process.
   - `mode: restart`, `check-on-startup: false`, `check-interval-minutes: 1` with players in an
     active duel: the periodic check stages the update, `/ad update status` shows
     `waiting for active duel(s)`, the duel ends normally, players receive the restart countdown
     messages, and the server restarts into the new version.
   - `/ad update install` works even with `auto-update.enabled: false` (manual check, download,
     replace and relaunch).
4. Restore the test server's JAR, remove `plugins/ActiveDuels/update/`, and set the feed URL back
   to the default GitHub endpoint after the test. On Paper, removing `plugins/.paper-remapped/`
   forces a clean remap after restoring JARs.

## 26.x smoke tests

Mineflayer does not speak the 26.x protocol yet. For Paper 26.3/26.4.1 we used `rcon.js` instead:

```bash
node rcon.js "ad kitadmin preview ladder true" "ad kitadmin preview copper true" \
  "ad arena info default" "ad arena generate rcontest <x> <y> <z> 24" "ad arena info rcontest" \
  "ad arena resave rcontest" "ad arena paste rcontest" "ad arena delete rcontest" \
  "ad integrations" "ad update status" "ad reload"
```

This verifies plugin boot, `auto-update` config migration, update status, default arena
generation/upgrade, the vanilla-only enchantment engine (every armor enchantment, Lunge III,
copper and netherite gear, supplies unenchanted), schematic capture/paste, `/ad integrations`
and config reload on the newest servers.
