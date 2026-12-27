# MockLifesteal (test-only plugin)

A tiny Paper/Spigot plugin used by the ActiveDuels end-to-end suites to simulate a lifesteal plugin
without installing a real one. It is **not** part of the ActiveDuels release JAR and is not needed on
a production server.

On every `PlayerDeathEvent` it removes 2 max health (one heart) from the victim and gives 2 max health
(one heart) to the killer. It can also force a real death bypassing `EntityDamageEvent` so the
`PlayerDeathEvent` safety net can be tested:

| Command | Effect |
| --- | --- |
| `/mockls reset` | Sets every online player back to 20 max health and full health |
| `/mockls passive on\|off` | While passive, deaths are logged but hearts are never changed |
| `/mockls kill <victim>` | `victim.setHealth(0)` (fires `PlayerDeathEvent`, no damage event) |
| `/mockls killpvp <victim> <killer>` | Same as `kill`, and this plugin credits the kill to `<killer>` |

## Build

Requires JDK 8+ and any `spigot-api` JAR (1.13.2 or newer):

```bash
javac --release 8 -cp path/to/spigot-api.jar -d classes src/mockls/MockLifesteal.java
cp plugin.yml classes/
cd classes && jar cf ../MockLifesteal.jar .
```

Drop `MockLifesteal.jar` into the test server's `plugins/` folder and restart.
