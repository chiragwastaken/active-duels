package mockls;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Test-only plugin used by the ActiveDuels end-to-end suites. It mimics a lifesteal plugin that changes
 * players' max-health hearts on PlayerDeathEvent, and provides commands to force real deaths without
 * going through EntityDamageEvent (which ActiveDuels turns into a knockout).
 *
 * Commands:
 *   /mockls reset                         restore every online player to 20 max health and full health
 *   /mockls passive on|off                when on, deaths are logged but hearts are never changed
 *   /mockls kill <victim>                 setHealth(0) on a player (fires PlayerDeathEvent)
 *   /mockls killpvp <victim> <killer>     setHealth(0) and credit the kill to <killer> for this plugin
 */
public final class MockLifesteal extends JavaPlugin implements Listener {
    private final Map<UUID, UUID> forcedKillers = new HashMap<UUID, UUID>();
    private boolean passive = false;

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("MockLifesteal enabled");
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        UUID forced = forcedKillers.remove(victim.getUniqueId());
        if (forced != null) {
            killer = getServer().getPlayer(forced);
        }
        if (passive) {
            getLogger().info("MockLifesteal (passive): death of " + victim.getName() + " (no heart changes)");
            return;
        }
        double vMax = victim.getMaxHealth();
        if (vMax - 2.0D >= 2.0D) {
            victim.setMaxHealth(vMax - 2.0D);
        }
        if (killer != null && !killer.getUniqueId().equals(victim.getUniqueId())) {
            double kMax = killer.getMaxHealth();
            if (kMax + 2.0D <= 40.0D) {
                killer.setMaxHealth(kMax + 2.0D);
            }
        }
        getLogger().info("MockLifesteal: death of " + victim.getName() + " killer=" + (killer == null ? "none" : killer.getName())
                + " victimMax=" + victim.getMaxHealth() + " killerMax=" + (killer == null ? "n/a" : String.valueOf(killer.getMaxHealth())));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length >= 2 && args[0].equalsIgnoreCase("passive")) {
            passive = args[1].equalsIgnoreCase("on");
            sender.sendMessage("MockLifesteal passive=" + passive);
            return true;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("kill")) {
            Player victim = getServer().getPlayerExact(args[1]);
            if (victim == null) {
                sender.sendMessage("MockLifesteal: victim not online");
                return true;
            }
            victim.setHealth(0.0D);
            sender.sendMessage("MockLifesteal killed " + victim.getName());
            return true;
        }
        if (args.length >= 3 && args[0].equalsIgnoreCase("killpvp")) {
            Player victim = getServer().getPlayerExact(args[1]);
            Player killer = getServer().getPlayerExact(args[2]);
            if (victim == null || killer == null) {
                sender.sendMessage("MockLifesteal: victim or killer not online");
                return true;
            }
            forcedKillers.put(victim.getUniqueId(), killer.getUniqueId());
            victim.setHealth(0.0D);
            sender.sendMessage("MockLifesteal killed " + victim.getName() + " (credited to " + killer.getName() + ")");
            return true;
        }
        for (Player online : getServer().getOnlinePlayers()) {
            online.setMaxHealth(20.0D);
            online.setHealth(20.0D);
        }
        sender.sendMessage("MockLifesteal hearts reset to 20");
        return true;
    }
}
