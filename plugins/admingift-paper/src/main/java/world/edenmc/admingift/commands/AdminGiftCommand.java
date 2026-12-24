package world.edenmc.admingift.commands;

import co.aikar.commands.BaseCommand;
import co.aikar.commands.annotation.CommandAlias;
import co.aikar.commands.annotation.CommandCompletion;
import co.aikar.commands.annotation.CommandPermission;
import co.aikar.commands.annotation.Description;
import co.aikar.commands.annotation.Subcommand;
import co.aikar.commands.annotation.Syntax;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import world.edenmc.admingift.AdminGift;
import world.edenmc.admingift.Gift;

@CommandAlias("admingift")
@CommandPermission("admingift.admin")
public class AdminGiftCommand extends BaseCommand {

    private final AdminGift plugin;

    public AdminGiftCommand(AdminGift plugin) {
        this.plugin = plugin;
    }

    @Subcommand("reload")
    @Description("Reload gifts from the config")
    public void reload(CommandSender sender) {
        this.plugin.reload();
        sender.sendMessage(Component.text("Loaded " + this.plugin.getGiftConfig().getGifts().size()
            + " gift(s).", NamedTextColor.GREEN));
    }

    @Subcommand("list")
    @Description("List every configured gift")
    public void list(CommandSender sender) {
        if (this.plugin.getGiftConfig().getGifts().isEmpty()) {
            sender.sendMessage(Component.text("No gifts are configured.", NamedTextColor.YELLOW));
            return;
        }
        sender.sendMessage(Component.text("Configured gifts:", NamedTextColor.GOLD));
        LocalDate today = this.plugin.getGiftConfig().today();
        for (Gift gift : this.plugin.getGiftConfig().getGifts()) {
            String permission = gift.permission() == null ? "" : " (needs " + gift.permission() + ")";
            String dates = gift.dates().isRestricted() ? " (on " + gift.dates() + ")" : "";
            String status = "";
            if (!gift.enabled()) {
                status = " [disabled]";
            } else if (!gift.isAvailable(today)) {
                status = " [not available today]";
            }
            sender.sendMessage(Component.text(" - " + gift.key() + ": " + gift.items().getTotalItemAmount()
                + " item(s)" + permission + dates + status,
                gift.isAvailable(today) ? NamedTextColor.WHITE : NamedTextColor.GRAY));
        }
    }

    @Subcommand("check")
    @Syntax("<player>")
    @CommandCompletion("@allplayers")
    @Description("Show which gifts a player has redeemed")
    public void check(CommandSender sender, OfflinePlayer target) {
        Set<String> redeemed = this.plugin.getRedeemedGifts().getRedeemed(target.getUniqueId());
        String name = target.getName() == null ? target.getUniqueId().toString() : target.getName();
        if (redeemed.isEmpty()) {
            sender.sendMessage(Component.text(name + " has not redeemed any gifts.", NamedTextColor.YELLOW));
            return;
        }
        sender.sendMessage(Component.text(name + " has redeemed: ", NamedTextColor.GOLD)
            .append(Component.text(String.join(", ", redeemed), NamedTextColor.WHITE)));
    }

    @Subcommand("reset")
    @Syntax("<player> <gift>")
    @CommandCompletion("@allplayers @gifts")
    @Description("Let a player redeem a gift again")
    public void reset(CommandSender sender, OfflinePlayer target, String key) {
        String normalized = key.toLowerCase(Locale.ROOT);
        String name = target.getName() == null ? target.getUniqueId().toString() : target.getName();
        if (this.plugin.getRedeemedGifts().reset(target.getUniqueId(), normalized)) {
            this.plugin.info(sender.getName() + " reset gift " + normalized + " for " + name);
            sender.sendMessage(Component.text(name + " can redeem " + normalized + " again.", NamedTextColor.GREEN));
        } else {
            sender.sendMessage(Component.text(name + " has not redeemed " + normalized + ".", NamedTextColor.YELLOW));
        }
    }
}
