package vg.civcraft.mc.namelayer.events;

import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import vg.civcraft.mc.namelayer.GroupManager.PlayerType;
import vg.civcraft.mc.namelayer.NameLayerPlugin;
import vg.civcraft.mc.namelayer.group.Group;

public class PromotePlayerEvent extends Event implements Cancellable {

    private static final HandlerList handlers = new HandlerList();

    private boolean finished;
    private boolean cancelled;
    private UUID uuid;
    private Group g;
    private PlayerType c;
    private PlayerType f;

    public PromotePlayerEvent(Player p, Group g, PlayerType currentType, PlayerType futureType) {
        this(p.getUniqueId(), g, currentType, futureType);
    }

    /**
     * Use this for players who may be offline.
     */
    public PromotePlayerEvent(UUID uuid, Group g, PlayerType currentType, PlayerType futureType) {
        this.uuid = uuid;
        this.g = g;
        this.c = currentType;
        this.f = futureType;
        NameLayerPlugin.log(Level.WARNING, "Promote Player Event Occured");
    }

    /**
     * @return The player whose rank is changing, or null if they're offline. Use {@link #getPlayerUUID()} instead.
     */
    public Player getPlayer() {
        return Bukkit.getPlayer(this.uuid);
    }

    public UUID getPlayerUUID() {
        return this.uuid;
    }

    public Group getGroup() {
        return g;
    }

    public PlayerType getCurrentPlayerType() {
        return c;
    }

    public PlayerType getFuturePlayerType() {
        return f;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public void setCancelled(boolean setvalue) {
        cancelled = setvalue;
    }

    @Override
    public HandlerList getHandlers() {
        return handlers;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }

    public void setHasFinished(boolean value) {
        finished = value;
    }

    public boolean hasFinished() {
        return finished;
    }

}
