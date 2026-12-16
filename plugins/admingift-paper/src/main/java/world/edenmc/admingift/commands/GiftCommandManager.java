package world.edenmc.admingift.commands;

import co.aikar.commands.BukkitCommandCompletionContext;
import co.aikar.commands.CommandCompletions;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import world.edenmc.admingift.AdminGift;
import world.edenmc.admingift.Gift;
import vg.civcraft.mc.civmodcore.commands.CommandManager;

public class GiftCommandManager extends CommandManager {

    private final AdminGift plugin;

    public GiftCommandManager(AdminGift plugin) {
        super(plugin);
        this.plugin = plugin;
    }

    @Override
    public void registerCommands() {
        this.registerCommand(new GiftCommand(this.plugin));
        this.registerCommand(new AdminGiftCommand(this.plugin));
    }

    @Override
    public void registerCompletions(@NotNull CommandCompletions<BukkitCommandCompletionContext> completions) {
        super.registerCompletions(completions);
        // Gifts the sender could redeem right now
        completions.registerCompletion("redeemablegifts", context -> {
            Player player = context.getPlayer();
            return this.plugin.getGiftConfig().getGifts().stream()
                .filter(gift -> player == null || GiftCommand.canRedeem(this.plugin, player, gift))
                .map(Gift::key)
                .toList();
        });
        completions.registerCompletion("gifts", context -> this.plugin.getGiftConfig().getGifts().stream()
            .map(Gift::key)
            .toList());
    }
}
