package com.chiragwastaken.activeduels.hook;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.duel.Duel;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventException;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Soft integration with lifesteal plugins.
 *
 * <p>Nothing here is a hard dependency: plugins are discovered at runtime, their own events/APIs are
 * used when they are present, and any reflection failure simply falls back to the generic protection
 * in {@code DuelListener} (lethal hits end the duel as a knockout) and {@code PlayerSnapshot}
 * (max-health attribute restored after the duel).</p>
 *
 * <p>When {@code lifesteal.count-duel-deaths} is false (the default) ActiveDuels guarantees that a duel
 * death never takes a heart, never gives a heart and never eliminates/bans a fighter. When it is true,
 * the installed lifesteal plugin handles duel deaths normally.</p>
 */
public final class LifestealHook {
    /** Event classes fired by LifeStealZ (ZetaPlugins) before it removes/gives hearts or eliminates a player. */
    private static final String[] LIFESTEALZ_EVENTS = {
            "com.zetaplugins.lifestealz.events.death.ZPlayerPvPDeathEvent",
            "com.zetaplugins.lifestealz.events.death.ZPlayerNaturalDeathEvent",
            "com.zetaplugins.lifestealz.events.death.ZPlayerEliminationEvent"
    };

    private final ActiveDuelsPlugin plugin;
    private final LinkedHashSet<String> detected = new LinkedHashSet<String>();
    private final Listener dynamicListener = new Listener() {
    };
    /** SimpleLifesteal heart balances captured at duel start (keyed by fighter UUID). */
    private final Map<UUID, Integer> simpleLifestealHearts = new LinkedHashMap<UUID, Integer>();
    private boolean lifeStealZHooksRegistered;
    private boolean lifeStealZWarned;
    private boolean simpleLifestealWarned;

    public LifestealHook(ActiveDuelsPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ detection

    /** Re-scans installed plugins and registers plugin-specific hooks. Safe to call on reload. */
    public void detect() {
        detected.clear();
        for (Plugin installed : Bukkit.getPluginManager().getPlugins()) {
            if (installed == null || !installed.isEnabled()) {
                continue;
            }
            if (isLifestealPluginName(installed.getName())) {
                detected.add(installed.getName());
            }
        }
        registerLifeStealZHooks();
        if (!detected.isEmpty()) {
            plugin.getLogger().info("Detected lifesteal plugin(s): " + join(new ArrayList<String>(detected))
                    + ". Duel deaths " + (isBlocking() ? "will NOT take or give hearts (lifesteal.count-duel-deaths=false)."
                    : "WILL be handled by them (lifesteal.count-duel-deaths=true)."));
        }
    }

    static boolean isLifestealPluginName(String name) {
        if (name == null) {
            return false;
        }
        String normalized = name.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "").replace(" ", "");
        if (normalized.equals("activeduels")) {
            return false;
        }
        return normalized.contains("lifesteal") || normalized.contains("soulsteal")
                || normalized.contains("heartsteal") || normalized.equals("lsmp") || normalized.equals("lssmp");
    }

    public List<String> detectedPlugins() {
        return new ArrayList<String>(detected);
    }

    public boolean hasDetectedPlugin() {
        return !detected.isEmpty();
    }

    /** True when duel deaths must not affect hearts. */
    public boolean isBlocking() {
        return !plugin.getSettings().lifestealDuelDeaths;
    }

    // ------------------------------------------------------------------ LifeStealZ custom events

    private void registerLifeStealZHooks() {
        if (lifeStealZHooksRegistered) {
            return;
        }
        if (Bukkit.getPluginManager().getPlugin("LifeStealZ") == null) {
            return;
        }
        boolean registeredAny = false;
        for (String className : LIFESTEALZ_EVENTS) {
            try {
                Class<?> raw = Class.forName(className);
                if (!Event.class.isAssignableFrom(raw) || !Cancellable.class.isAssignableFrom(raw)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                final Class<? extends Event> eventClass = (Class<? extends Event>) raw;
                Bukkit.getPluginManager().registerEvent(eventClass, dynamicListener, EventPriority.LOWEST,
                        new EventExecutor() {
                            @Override
                            public void execute(Listener listener, Event event) throws EventException {
                                handleLifeStealZEvent(event);
                            }
                        }, plugin);
                registeredAny = true;
            } catch (Throwable ignored) {
                // Event class not present in this LifeStealZ version; the generic protection still applies.
            }
        }
        if (registeredAny) {
            lifeStealZHooksRegistered = true;
        } else if (!lifeStealZWarned) {
            lifeStealZWarned = true;
            plugin.getLogger().info("LifeStealZ is installed, but its custom death events were not found; "
                    + "using the generic knockout/max-health protection instead.");
        }
    }

    private void handleLifeStealZEvent(Event event) {
        if (!isBlocking() || !(event instanceof Cancellable)) {
            return;
        }
        Player victim = playerFrom(event);
        if (victim == null) {
            return;
        }
        if (plugin.getDuelManager().getDuel(victim) != null) {
            ((Cancellable) event).setCancelled(true);
        }
    }

    private static Player playerFrom(Event event) {
        String[] methods = {"getEntity", "getPlayer"};
        for (String name : methods) {
            try {
                Method method = event.getClass().getMethod(name);
                Object value = method.invoke(event);
                if (value instanceof Player) {
                    return (Player) value;
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            Method original = event.getClass().getMethod("getOriginalEvent");
            Object value = original.invoke(event);
            if (value instanceof PlayerDeathEvent) {
                return ((PlayerDeathEvent) value).getEntity();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    // ------------------------------------------------------------------ SimpleLifesteal heart database

    /** Captures plugin-specific heart balances right before a duel starts. */
    public void onDuelStart(Duel duel) {
        if (duel == null || !isBlocking()) {
            return;
        }
        captureSimpleLifesteal(duel.getPlayer1());
        captureSimpleLifesteal(duel.getPlayer2());
    }

    /** Restores plugin-specific heart balances after a duel if a lifesteal plugin changed them. */
    public void onDuelFinished(Duel duel) {
        if (duel == null) {
            return;
        }
        try {
            if (isBlocking()) {
                restoreSimpleLifesteal(duel.getPlayer1());
                restoreSimpleLifesteal(duel.getPlayer2());
            }
        } finally {
            simpleLifestealHearts.remove(duel.getPlayer1());
            simpleLifestealHearts.remove(duel.getPlayer2());
        }
    }

    public void shutdown() {
        simpleLifestealHearts.clear();
    }

    /**
     * SimpleLifesteal stores hearts in its own database, so max-health restoration alone is not enough.
     * Its main class references optional soft-dependencies (for example ChromaTag) in method signatures,
     * which makes plain Class#getDeclaredField / getMethod fail with NoClassDefFoundError when those
     * plugins are absent. A MethodHandle lookup resolves only the requested field, so it works on every
     * install and with or without the optional plugins. All MethodHandle calls are reflective so the
     * plugin still compiles and runs on Java 8.
     */
    private static Object simpleLifestealData(Plugin simple) throws Exception {
        ClassLoader loader = simple.getClass().getClassLoader();
        Class<?> dataClass = Class.forName("com.jellypudding.simpleLifesteal.managers.PlayerDataManager", false, loader);
        Class<?> methodHandles = Class.forName("java.lang.invoke.MethodHandles");
        Class<?> lookupClass = Class.forName("java.lang.invoke.MethodHandles$Lookup");
        Object lookup = methodHandles.getMethod("lookup").invoke(null);
        Object privateLookup = methodHandles.getMethod("privateLookupIn", Class.class, lookupClass)
                .invoke(null, simple.getClass(), lookup);
        Method findGetter = lookupClass.getMethod("findGetter", Class.class, String.class, Class.class);
        Object getter = null;
        for (String name : new String[]{"playerDataManager", "dataManager"}) {
            try {
                getter = findGetter.invoke(privateLookup, simple.getClass(), name, dataClass);
                break;
            } catch (Throwable ignored) {
            }
        }
        if (getter == null) {
            return null;
        }
        Method invokeWithArguments = Class.forName("java.lang.invoke.MethodHandle")
                .getMethod("invokeWithArguments", List.class);
        return invokeWithArguments.invoke(getter, java.util.Collections.singletonList(simple));
    }

    private void captureSimpleLifesteal(UUID uuid) {
        if (uuid == null || !detected.contains("SimpleLifesteal")) {
            return;
        }
        try {
            Plugin simple = Bukkit.getPluginManager().getPlugin("SimpleLifesteal");
            if (simple == null || !simple.isEnabled()) {
                return;
            }
            Object data = simpleLifestealData(simple);
            if (data == null) {
                return;
            }
            Method get = data.getClass().getMethod("getPlayerHearts", UUID.class);
            Object value = get.invoke(data, uuid);
            if (value instanceof Integer) {
                simpleLifestealHearts.put(uuid, (Integer) value);
            }
        } catch (Throwable ex) {
            if (!simpleLifestealWarned) {
                simpleLifestealWarned = true;
                plugin.getLogger().log(java.util.logging.Level.WARNING,
                        "SimpleLifesteal heart hook unavailable; falling back to the generic max-health protection.", ex);
            }
        }
    }

    private void restoreSimpleLifesteal(UUID uuid) {
        Integer previous = uuid == null ? null : simpleLifestealHearts.get(uuid);
        if (previous == null) {
            return;
        }
        try {
            Plugin simple = Bukkit.getPluginManager().getPlugin("SimpleLifesteal");
            if (simple == null || !simple.isEnabled()) {
                return;
            }
            Object data = simpleLifestealData(simple);
            if (data == null) {
                return;
            }
            Method get = data.getClass().getMethod("getPlayerHearts", UUID.class);
            Object currentValue = get.invoke(data, uuid);
            if (!(currentValue instanceof Integer)) {
                return;
            }
            int current = (Integer) currentValue;
            if (current == previous.intValue()) {
                return;
            }
            // PlayerDataManager#setPlayerHearts updates the live heart cache, max-health attribute and database.
            Method setHearts = data.getClass().getMethod("setPlayerHearts", UUID.class, int.class);
            setHearts.invoke(data, uuid, previous.intValue());
            plugin.getLogger().info("Restored SimpleLifesteal hearts for " + uuid + " after a duel ("
                    + current + " -> " + previous + ").");
        } catch (Throwable ex) {
            if (!simpleLifestealWarned) {
                simpleLifestealWarned = true;
                plugin.getLogger().warning("Could not restore SimpleLifesteal hearts after a duel: " + ex);
            }
        }
    }

    private static String join(List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (builder.length() > 0) {
                builder.append(", ");
            }
            builder.append(value);
        }
        return builder.toString();
    }
}
