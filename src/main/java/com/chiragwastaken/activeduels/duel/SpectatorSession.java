package com.chiragwastaken.activeduels.duel;

import org.bukkit.Location;

/** A player currently watching a duel. */
public final class SpectatorSession {
    private final Duel duel;
    private final Location originalLocation;
    private Location lastSafe;
    private long lastMessageAt;

    public SpectatorSession(Duel duel, Location originalLocation, Location lastSafe) {
        this.duel = duel;
        this.originalLocation = originalLocation.clone();
        this.lastSafe = lastSafe == null ? null : lastSafe.clone();
    }

    public Duel getDuel() {
        return duel;
    }

    public Location getOriginalLocation() {
        return originalLocation.clone();
    }

    public Location getLastSafe() {
        return lastSafe == null ? null : lastSafe.clone();
    }

    public void setLastSafe(Location lastSafe) {
        this.lastSafe = lastSafe == null ? null : lastSafe.clone();
    }

    public boolean canMessage(long now) {
        if (now - lastMessageAt < 1500L) {
            return false;
        }
        lastMessageAt = now;
        return true;
    }
}
