package com.github.longboyy.eve.listeners;

import com.github.longboyy.eve.EvePermissionHandler;
import com.github.longboyy.eve.EvePlugin;
import com.github.longboyy.eve.model.Relay;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import vg.civcraft.mc.namelayer.NameLayerAPI;
import vg.civcraft.mc.namelayer.events.GroupPermissionRemovalEvent;
import vg.civcraft.mc.namelayer.events.GroupRemovePlayerEvent;
import vg.civcraft.mc.namelayer.events.PromotePlayerEvent;
import vg.civcraft.mc.namelayer.group.Group;

/**
 * Deletes relays whose creator has left the group or can no longer create relays for it.
 * <p>
 * NameLayer fires these events before it applies the change, so permission checks wait a tick to see the new state.
 */
public class NamelayerListener implements Listener {

    private final EvePlugin plugin;

    public NamelayerListener(EvePlugin plugin){
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerRemoved(GroupRemovePlayerEvent event){
        Group group = event.getGroup();
        UUID player = event.getPlayer();
        Bukkit.getScheduler().runTaskAsynchronously(this.plugin, () -> {
            List<Relay> removed = this.plugin.getRelayManager().removeRelaysCreatedBy(group.getGroupId(), player);
            this.report(group, removed, "its creator `" + this.nameOf(player) + "` is no longer on the group");
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRankChanged(PromotePlayerEvent event){
        this.recheckLater(event.getGroup());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPermissionRemoved(GroupPermissionRemovalEvent event){
        if(event.getPermission() != EvePermissionHandler.getCreateRelayPermission()) return;
        this.recheckLater(event.getGroup());
    }

    private void recheckLater(Group group){
        Bukkit.getScheduler().runTaskLaterAsynchronously(this.plugin, () -> {
            List<Relay> removed = this.plugin.getRelayManager().removeRelaysWithoutCreatePermission(group);
            this.report(group, removed, "its creator no longer has permission to create relays for the group");
        }, 1L);
    }

    private void report(Group group, List<Relay> removed, String reason){
        for(Relay relay : removed){
            this.plugin.getLogger().info("Deleted relay #" + relay.getRelayId() + " (" + relay.getType().name()
                + ", channel " + relay.getChannelId() + ") for group " + group.getName() + ": " + reason);
            this.plugin.getRelayManager().announceRelayRemoved(relay, group.getName(), reason);
        }
    }

    private String nameOf(UUID uuid){
        String name = NameLayerAPI.getCurrentName(uuid);
        return name == null ? uuid.toString() : name;
    }

}
