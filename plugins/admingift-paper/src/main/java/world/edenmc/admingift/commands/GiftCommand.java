package world.edenmc.admingift.commands;

import co.aikar.commands.BaseCommand;
import co.aikar.commands.annotation.CommandAlias;
import co.aikar.commands.annotation.CommandCompletion;
import co.aikar.commands.annotation.CommandPermission;
import co.aikar.commands.annotation.Default;
import co.aikar.commands.annotation.Description;
import co.aikar.commands.annotation.Subcommand;
import co.aikar.commands.annotation.Syntax;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import world.edenmc.admingift.AdminGift;
import world.edenmc.admingift.Gift;
import vg.civcraft.mc.civmodcore.inventory.items.ItemMap;

@CommandAlias("gift|gifts")
@CommandPermission("admingift.redeem")
public class GiftCommand extends BaseCommand {

    private final AdminGift plugin;

    public GiftCommand(AdminGift plugin) {
        this.plugin = plugin;
    }

    /**
     * @return Whether the gift is available today and the player is allowed to and has not yet redeemed it
     */
    static boolean canRedeem(AdminGift plugin, Player player, Gift gift) {
        if (!gift.isAvailable(plugin.getGiftConfig().today())) {
            return false;
        }
        if (gift.permission() != null && !player.hasPermission(gift.permission())) {
            return false;
        }
        return !plugin.getRedeemedGifts().hasRedeemed(player.getUniqueId(), gift.key());
    }

    @Default
    @Subcommand("list")
    @Description("List the gifts you can still redeem")
    public void list(Player player) {
        List<String> available = this.plugin.getGiftConfig().getGifts().stream()
            .filter(gift -> canRedeem(this.plugin, player, gift))
            .map(Gift::key)
            .toList();
        if (available.isEmpty()) {
            player.sendMessage(Component.text("You have no gifts to redeem.", NamedTextColor.YELLOW));
            return;
        }
        player.sendMessage(Component.text("Gifts you can redeem: ", NamedTextColor.GOLD)
            .append(Component.text(String.join(", ", available), NamedTextColor.WHITE)));
        player.sendMessage(Component.text("Use /gift redeem <gift> to claim one.", NamedTextColor.GRAY));
    }

    @Subcommand("redeem|claim")
    @Syntax("<gift>")
    @CommandCompletion("@redeemablegifts")
    @Description("Redeem a gift")
    public void redeem(Player player, String key) {
        Gift gift = this.plugin.getGiftConfig().getGift(key);
        // Hide disabled gifts and gifts the player lacks the permission for, so their names stay secret
        if (gift == null || !gift.enabled()
            || (gift.permission() != null && !player.hasPermission(gift.permission()))) {
            player.sendMessage(Component.text("There is no gift called " + key + ".", NamedTextColor.RED));
            return;
        }
        if (this.plugin.getRedeemedGifts().hasRedeemed(player.getUniqueId(), gift.key())) {
            player.sendMessage(Component.text("You have already redeemed " + gift.key() + ".", NamedTextColor.RED));
            return;
        }
        if (!gift.isAvailable(this.plugin.getGiftConfig().today())) {
            player.sendMessage(Component.text(gift.key() + " can't be redeemed today.", NamedTextColor.RED));
            return;
        }
        ItemMap items = gift.copyItems();
        if (!items.fitsIn(player.getInventory())) {
            player.sendMessage(Component.text("Make some room in your inventory before redeeming "
                + gift.key() + ".", NamedTextColor.RED));
            return;
        }

        // Record first, so nothing that goes wrong while handing out items can let it be redeemed again
        this.plugin.getRedeemedGifts().markRedeemed(player.getUniqueId(), gift.key());
        for (ItemStack item : items.getItemStackRepresentation()) {
            player.getInventory().addItem(item).values()
                .forEach(leftover -> player.getWorld().dropItem(player.getLocation(), leftover));
        }
        this.plugin.info(player.getName() + " (" + player.getUniqueId() + ") redeemed gift " + gift.key());

        if (gift.message() != null) {
            player.sendMessage(MiniMessage.miniMessage().deserialize(gift.message()));
        } else {
            player.sendMessage(Component.text("You redeemed " + gift.key() + "!", NamedTextColor.GREEN));
        }
    }
}
