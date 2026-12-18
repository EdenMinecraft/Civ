package com.github.longboyy.eve.model;

import java.util.UUID;
import org.jetbrains.annotations.Nullable;

public class Relay {

    private final int groupId;
    private final String guildId;
    private final String channelId;
    private final int relayId;
    private final RelayType type;
    private final @Nullable UUID creator;

    public Relay(int groupId, String guildId, String channelId, int relayId, RelayType type, @Nullable UUID creator){
        this.groupId = groupId;
        this.guildId = guildId;
        this.channelId = channelId;
        this.relayId = relayId;
        this.type = type;
        this.creator = creator;
    }

    public String getChannelId() {
        return channelId;
    }

    public String getGuildId() {
        return guildId;
    }

    public int getGroupId() {
        return groupId;
    }

    public int getRelayId() {
        return relayId;
    }

    public RelayType getType() {
        return type;
    }

    /**
     * @return The player who created this relay, or null for relays created before creators were recorded.
     */
    public @Nullable UUID getCreator() {
        return this.creator;
    }

}
