package com.chiragwastaken.activeduels.duel;

import com.chiragwastaken.activeduels.kit.KitChoice;

import java.util.UUID;

/** A pending challenge from one player to another. */
public final class DuelRequest {
    private final UUID sender;
    private final String senderName;
    private final UUID target;
    private final String targetName;
    private final KitChoice choice;
    private final long createdAt;

    public DuelRequest(UUID sender, String senderName, UUID target, String targetName, KitChoice choice, long createdAt) {
        this.sender = sender;
        this.senderName = senderName;
        this.target = target;
        this.targetName = targetName;
        this.choice = choice;
        this.createdAt = createdAt;
    }

    public UUID getSender() {
        return sender;
    }

    public String getSenderName() {
        return senderName;
    }

    public UUID getTarget() {
        return target;
    }

    public String getTargetName() {
        return targetName;
    }

    public KitChoice getChoice() {
        return choice;
    }

    public long getCreatedAt() {
        return createdAt;
    }
}
