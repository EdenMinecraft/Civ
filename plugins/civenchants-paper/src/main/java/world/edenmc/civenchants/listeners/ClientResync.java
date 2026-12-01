package world.edenmc.civenchants.listeners;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.plugin.Plugin;

/**
 * Resends a player's open container next tick.
 *
 * <p>The client runs vanilla's own logic for tables and anvils and overwrites what it shows whenever their
 * slots change on its side. The server only resends values that changed since it last sent them, so anything
 * we compute differently from vanilla can be left showing the client's version. A full resync once the tick's
 * updates are done puts the server's version back.
 */
public final class ClientResync {

    private final Plugin plugin;
    // Players with a resync already scheduled this tick; one inventory change often fires several events
    private final Set<UUID> pending = new HashSet<>();

    public ClientResync(Plugin plugin) {
        this.plugin = plugin;
    }

    /** Resyncs the player next tick, if they still have a container of this type open then. */
    public void schedule(Player player, InventoryType type) {
        if (!this.pending.add(player.getUniqueId())) {
            return;
        }
        Bukkit.getScheduler().runTask(this.plugin, () -> {
            this.pending.remove(player.getUniqueId());
            if (player.isOnline() && player.getOpenInventory().getType() == type) {
                player.updateInventory();
            }
        });
    }
}
