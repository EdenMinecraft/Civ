package vg.civcraft.mc.namelayer.events;

import java.util.UUID;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import vg.civcraft.mc.namelayer.GroupManager.PlayerType;
import vg.civcraft.mc.namelayer.group.Group;

/**
 * Called before a player is removed from a group, either by being kicked or by leaving.
 * Not called when a player's rank changes (promotion or group transfer), even though
 * that internally removes and re-adds them.
 */
public class GroupRemovePlayerEvent extends Event implements Cancellable {

    private static final HandlerList handlers = new HandlerList();

    public enum Cause {
        /** Removed by another player. */
        KICKED,
        /** The player left the group themselves. */
        LEFT
    }

    private final Group group;
    private final UUID player;
    private final PlayerType rank;
    private final UUID remover;
    private final Cause cause;
    private boolean cancelled;

    public GroupRemovePlayerEvent(@NotNull Group group, @NotNull UUID player, @Nullable PlayerType rank,
                                  @Nullable UUID remover, @NotNull Cause cause) {
        this.group = group;
        this.player = player;
        this.rank = rank;
        this.remover = remover;
        this.cause = cause;
    }

    /** @return The group the player is being removed from. */
    public @NotNull Group getGroup() {
        return this.group;
    }

    /** @return The UUID of the player being removed. */
    public @NotNull UUID getPlayer() {
        return this.player;
    }

    /** @return The rank the player held before removal. */
    public @Nullable PlayerType getRank() {
        return this.rank;
    }

    /** @return The UUID of the player doing the removal; the removed player themselves when they left. */
    public @Nullable UUID getRemover() {
        return this.remover;
    }

    public @NotNull Cause getCause() {
        return this.cause;
    }

    @Override
    public boolean isCancelled() {
        return this.cancelled;
    }

    @Override
    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return handlers;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }
}
