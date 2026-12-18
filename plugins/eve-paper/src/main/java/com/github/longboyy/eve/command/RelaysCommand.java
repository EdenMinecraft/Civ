package com.github.longboyy.eve.command;

import co.aikar.commands.BaseCommand;
import co.aikar.commands.BukkitCommandCompletionContext;
import co.aikar.commands.InvalidCommandArgument;
import co.aikar.commands.annotation.CommandAlias;
import co.aikar.commands.annotation.CommandCompletion;
import co.aikar.commands.annotation.Description;
import co.aikar.commands.annotation.Subcommand;
import co.aikar.commands.annotation.Syntax;
import com.github.longboyy.eve.EvePermissionHandler;
import com.github.longboyy.eve.EvePlugin;
import com.github.longboyy.eve.model.Relay;
import github.scarsz.discordsrv.dependencies.jda.api.JDA;
import github.scarsz.discordsrv.dependencies.jda.api.entities.GuildChannel;
import github.scarsz.discordsrv.util.DiscordUtil;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import vg.civcraft.mc.civmodcore.commands.TabComplete;
import vg.civcraft.mc.civmodcore.ui.CivText;
import vg.civcraft.mc.civmodcore.ui.CivUI;
import vg.civcraft.mc.namelayer.GroupManager;
import vg.civcraft.mc.namelayer.NameLayerAPI;
import vg.civcraft.mc.namelayer.command.TabCompleters.GroupTabCompleter;
import vg.civcraft.mc.namelayer.group.Group;
import vg.civcraft.mc.namelayer.permission.PermissionType;

@CommandAlias("relays|relay")
public class RelaysCommand extends BaseCommand {

    private final EvePlugin plugin;

    public RelaysCommand(EvePlugin plugin){
        this.plugin = plugin;
    }

    @Subcommand("list")
    @Syntax("<group>")
    @Description("List a group's Discord relays")
    @CommandCompletion("@Eve_RelayGroups")
    public void onList(Player player, String groupName){
        Group group = this.getGroupWithAccess(player, groupName, EvePermissionHandler.getListRelaysPermission(), "list");
        if(group == null) return;

        Set<Relay> relays = this.plugin.getRelayManager().getAllGroupRelays(group.getGroupId());
        if(relays.isEmpty()){
            CivUI.info(player, CivText.group(group.getName()), " has no relays");
            return;
        }

        CivUI.info(player, "Relays for ", CivText.group(group.getName()), ":");
        relays.stream()
            .sorted(Comparator.comparingInt(Relay::getRelayId))
            .forEach(relay -> player.sendMessage(CivText.info(" ")
                .append(CivText.value("#" + relay.getRelayId()))
                .append(CivText.info(" " + relay.getType().displayName() + " → "))
                .append(CivText.subject(this.describeChannel(relay)))
                .append(CivText.info(" (created by "))
                .append(CivText.subject(this.describeCreator(relay)))
                .append(CivText.info(")"))));
    }

    @Subcommand("delete|remove")
    @Syntax("<group> <relay id>")
    @Description("Delete one of a group's Discord relays, by the id shown in /relays list")
    @CommandCompletion("@Eve_RelayGroups @Eve_RelayIds")
    public void onDelete(Player player, String groupName, int relayId){
        Group group = this.getGroupWithAccess(player, groupName, EvePermissionHandler.getDeleteRelayPermission(), "delete");
        if(group == null) return;

        Relay relay = this.plugin.getRelayManager().getAllGroupRelays(group.getGroupId()).stream()
            .filter(r -> r.getRelayId() == relayId)
            .findFirst()
            .orElse(null);
        if(relay == null){
            CivUI.error(player, CivText.group(group.getName()), " has no relay ", CivText.value("#" + relayId));
            return;
        }

        // Database work stays off the main thread.
        Bukkit.getScheduler().runTaskAsynchronously(this.plugin, () -> {
            if(this.plugin.getRelayManager().removeRelay(relay)){
                CivUI.success(player, "Deleted ", relay.getType().displayName(), " relay ",
                    CivText.value("#" + relayId), " for ", CivText.group(group.getName()));
                this.plugin.getLogger().info(player.getName() + " deleted relay #" + relayId
                    + " (" + relay.getType().name() + ", channel " + relay.getChannelId() + ") for group " + group.getName());
            }else{
                CivUI.error(player, "Failed to delete relay ", CivText.value("#" + relayId));
            }
        });
    }

    @TabComplete("Eve_RelayGroups")
    public List<String> completeGroups(BukkitCommandCompletionContext context){
        return GroupTabCompleter.complete(context.getInput(), EvePermissionHandler.getListRelaysPermission(), context.getPlayer());
    }

    @TabComplete("Eve_RelayIds")
    public List<String> completeRelayIds(BukkitCommandCompletionContext context){
        Player player = context.getPlayer();
        if(player == null) return List.of();

        String groupName;
        try {
            // The group name is the only String argument before the relay id.
            groupName = context.getContextValue(String.class);
        } catch (InvalidCommandArgument ex) {
            return List.of();
        }

        Group group = GroupManager.getGroup(groupName);
        if(group == null) return List.of();
        if(!(NameLayerAPI.getGroupManager().hasAccess(group, player.getUniqueId(), EvePermissionHandler.getDeleteRelayPermission())
            || player.hasPermission("eve.admin"))){
            return List.of();
        }

        return this.plugin.getRelayManager().getAllGroupRelays(group.getGroupId()).stream()
            .map(Relay::getRelayId)
            .sorted()
            .map(String::valueOf)
            .filter(id -> id.startsWith(context.getInput()))
            .toList();
    }

    private Group getGroupWithAccess(Player player, String groupName, PermissionType permission, String action){
        Group group = GroupManager.getGroup(groupName);
        UUID uuid = player.getUniqueId();
        // Same message for missing groups and missing access, so players can't probe for group names.
        if(group == null || !(NameLayerAPI.getGroupManager().hasAccess(group, uuid, permission) || player.hasPermission("eve.admin"))){
            CivUI.error(player, "You don't have permission to ", action, " relays for ", CivText.group(groupName));
            return null;
        }
        return group;
    }

    private String describeChannel(Relay relay){
        JDA jda = DiscordUtil.getJda();
        GuildChannel channel = jda == null ? null : jda.getGuildChannelById(relay.getChannelId());
        if(channel == null){
            return "unknown channel (" + relay.getChannelId() + ")";
        }
        return "#" + channel.getName() + " in " + channel.getGuild().getName();
    }

    private String describeCreator(Relay relay){
        UUID creator = relay.getCreator();
        if(creator == null) return "unknown";
        String name = NameLayerAPI.getCurrentName(creator);
        return name == null ? creator.toString() : name;
    }

}
