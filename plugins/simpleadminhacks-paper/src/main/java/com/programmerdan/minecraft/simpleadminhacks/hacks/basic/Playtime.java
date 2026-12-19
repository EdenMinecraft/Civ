package com.programmerdan.minecraft.simpleadminhacks.hacks.basic;

import co.aikar.commands.BaseCommand;
import co.aikar.commands.annotation.CommandAlias;
import co.aikar.commands.annotation.CommandCompletion;
import co.aikar.commands.annotation.CommandPermission;
import co.aikar.commands.annotation.Description;
import co.aikar.commands.annotation.Optional;
import co.aikar.commands.annotation.Single;
import co.aikar.commands.annotation.Syntax;
import com.programmerdan.minecraft.simpleadminhacks.SimpleAdminHacks;
import com.programmerdan.minecraft.simpleadminhacks.framework.BasicHack;
import com.programmerdan.minecraft.simpleadminhacks.framework.BasicHackConfig;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import vg.civcraft.mc.civmodcore.commands.CommandManager;
import vg.civcraft.mc.civmodcore.ui.CivText;
import vg.civcraft.mc.civmodcore.ui.CivUI;
import vg.civcraft.mc.civmodcore.utilities.TextUtil;
import vg.civcraft.mc.namelayer.NameLayerAPI;

public final class Playtime extends BasicHack {

    private static final String PERMISSION_SELF = "simpleadmin.playtime";
    private static final String PERMISSION_OTHERS = "simpleadmin.playtime.others";
    private static final long MILLIS_PER_TICK = 50L;

    private final CommandManager commands;

    public Playtime(final SimpleAdminHacks plugin, final BasicHackConfig config) {
        super(plugin, config);
        this.commands = new CommandManager(plugin) {
            @Override
            public void registerCommands() {
                this.registerCommand(new PlaytimeCommand());
            }
        };
    }

    @Override
    public void onEnable() {
        super.onEnable();
        this.commands.init();
    }

    @Override
    public void onDisable() {
        this.commands.reset();
        super.onDisable();
    }

    @CommandPermission(PERMISSION_SELF)
    public static class PlaytimeCommand extends BaseCommand {

        @CommandAlias("playtime")
        @Syntax("[player]")
        @Description("Shows your playtime, or another player's if you're an admin")
        @CommandCompletion("@allplayers")
        public void showPlaytime(final CommandSender sender, @Optional @Single final String playerName) {
            if (playerName == null) {
                if (!(sender instanceof final Player player)) {
                    CivUI.error(sender, "Specify a player: ", CivText.value("/playtime <player>"));
                    return;
                }
                CivUI.info(sender, "Your playtime is ", CivText.value(formatPlaytime(player)));
                return;
            }
            final boolean isSelf = sender instanceof Player && sender.getName().equalsIgnoreCase(playerName);
            if (!isSelf && !sender.hasPermission(PERMISSION_OTHERS)) {
                CivUI.error(sender, "You can only view your own playtime");
                return;
            }
            final OfflinePlayer target = findPlayer(playerName);
            if (target == null || !(target.isOnline() || target.hasPlayedBefore())) {
                CivUI.error(sender, CivText.subject(playerName), " hasn't played on this server");
                return;
            }
            final String targetName = target.getName() == null ? playerName : target.getName();
            CivUI.info(sender, CivText.subject(targetName), "'s playtime is ", CivText.value(formatPlaytime(target)));
        }

        /**
         * Never falls back to {@link Bukkit#getOfflinePlayer(String)}, as that may block on a Mojang lookup.
         */
        private static @Nullable OfflinePlayer findPlayer(final @NotNull String name) {
            final Player online = Bukkit.getPlayerExact(name);
            if (online != null) {
                return online;
            }
            // NameLayer knows every player, whereas the server's own name cache is capped and expires
            if (Bukkit.getPluginManager().isPluginEnabled("NameLayer")) {
                final UUID uuid = NameLayerAPI.getUUID(name);
                if (uuid != null) {
                    return Bukkit.getOfflinePlayer(uuid);
                }
            }
            return Bukkit.getOfflinePlayerIfCached(name);
        }

        private static @NotNull String formatPlaytime(final @NotNull OfflinePlayer player) {
            // Despite its name, this statistic is measured in ticks
            final long millis = player.getStatistic(Statistic.PLAY_ONE_MINUTE) * MILLIS_PER_TICK;
            final String formatted = TextUtil.formatDuration(millis);
            return formatted.isEmpty() ? "0s" : formatted;
        }

    }

}
