package com.chiragwastaken.activeduels.duel;

import com.chiragwastaken.activeduels.arena.Arena;
import com.chiragwastaken.activeduels.kit.KitChoice;
import org.bukkit.Bukkit;
import org.bukkit.block.BlockState;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BossBar;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** Mutable runtime state of one duel. */
public final class Duel {
    public enum State {
        COUNTDOWN,
        ACTIVE,
        ENDED
    }

    private final String id;
    private final Arena arena;
    private final UUID player1;
    private final UUID player2;
    private final String name1;
    private final String name2;
    private final KitChoice choice;
    private final PlayerSnapshot snapshot1;
    private final PlayerSnapshot snapshot2;
    private final Deque<BlockState> journal = new ArrayDeque<BlockState>();
    private final LinkedHashSet<UUID> spectators = new LinkedHashSet<UUID>();

    private State state = State.COUNTDOWN;
    private int countdown;
    private int secondsLeft;
    private int totalSeconds;
    private long startedAt;
    private boolean ending;
    private BukkitTask task;
    private BossBar bossBar;

    public Duel(String id, Arena arena, UUID player1, String name1, PlayerSnapshot snapshot1,
                UUID player2, String name2, PlayerSnapshot snapshot2, KitChoice choice) {
        this.id = id;
        this.arena = arena;
        this.player1 = player1;
        this.name1 = name1;
        this.snapshot1 = snapshot1;
        this.player2 = player2;
        this.name2 = name2;
        this.snapshot2 = snapshot2;
        this.choice = choice;
    }

    public String getId() {
        return id;
    }

    public Arena getArena() {
        return arena;
    }

    public UUID getPlayer1() {
        return player1;
    }

    public UUID getPlayer2() {
        return player2;
    }

    public String getName1() {
        return name1;
    }

    public String getName2() {
        return name2;
    }

    public KitChoice getChoice() {
        return choice;
    }

    public boolean isParticipant(UUID uuid) {
        return player1.equals(uuid) || player2.equals(uuid);
    }

    public UUID opponentOf(UUID uuid) {
        if (player1.equals(uuid)) {
            return player2;
        }
        if (player2.equals(uuid)) {
            return player1;
        }
        return null;
    }

    public String nameOf(UUID uuid) {
        if (player1.equals(uuid)) {
            return name1;
        }
        if (player2.equals(uuid)) {
            return name2;
        }
        return "?";
    }

    public String opponentNameOf(UUID uuid) {
        if (player1.equals(uuid)) {
            return name2;
        }
        if (player2.equals(uuid)) {
            return name1;
        }
        return "?";
    }

    public PlayerSnapshot snapshotOf(UUID uuid) {
        if (player1.equals(uuid)) {
            return snapshot1;
        }
        if (player2.equals(uuid)) {
            return snapshot2;
        }
        return null;
    }

    public State getState() {
        return state;
    }

    public void setState(State state) {
        this.state = state;
    }

    public int getCountdown() {
        return countdown;
    }

    public void setCountdown(int countdown) {
        this.countdown = countdown;
    }

    public int getSecondsLeft() {
        return secondsLeft;
    }

    public void setSecondsLeft(int secondsLeft) {
        this.secondsLeft = secondsLeft;
    }

    public int getTotalSeconds() {
        return totalSeconds;
    }

    public void setTotalSeconds(int totalSeconds) {
        this.totalSeconds = totalSeconds;
    }

    public long getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(long startedAt) {
        this.startedAt = startedAt;
    }

    public boolean isEnding() {
        return ending;
    }

    public void setEnding(boolean ending) {
        this.ending = ending;
    }

    public BukkitTask getTask() {
        return task;
    }

    public void setTask(BukkitTask task) {
        this.task = task;
    }

    public BossBar getBossBar() {
        return bossBar;
    }

    public void setBossBar(BossBar bossBar) {
        this.bossBar = bossBar;
    }

    public Deque<BlockState> getJournal() {
        return journal;
    }

    public void recordBlock(BlockState before) {
        if (before != null && journal.size() < 50000) {
            journal.addLast(before);
        }
    }

    public Set<UUID> getSpectators() {
        return spectators;
    }

    public boolean isCountdown() {
        return state == State.COUNTDOWN;
    }

    public boolean isActive() {
        return state == State.ACTIVE;
    }

    public boolean isEnded() {
        return state == State.ENDED;
    }

    public org.bukkit.entity.Player onlinePlayer(UUID uuid) {
        return Bukkit.getPlayer(uuid);
    }
}
