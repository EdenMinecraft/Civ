package world.edenmc.civenchants.commands;

import co.aikar.commands.BaseCommand;
import co.aikar.commands.annotation.CommandAlias;
import co.aikar.commands.annotation.CommandCompletion;
import co.aikar.commands.annotation.CommandPermission;
import co.aikar.commands.annotation.Default;
import co.aikar.commands.annotation.Description;
import co.aikar.commands.annotation.Subcommand;
import co.aikar.commands.annotation.Syntax;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import world.edenmc.civenchants.enchant.EnchantManager;
import world.edenmc.civenchants.api.CivEnchantsAPI;
import world.edenmc.civenchants.api.CustomEnchant;
import world.edenmc.civenchants.enchant.EnchantStorage;

@CommandAlias("civenchants|cench")
@CommandPermission("civenchants.admin")
public class CivEnchantsCommand extends BaseCommand {

    private static final int MAX_ADMIN_LEVEL = 255;

    private final EnchantManager enchantManager;

    public CivEnchantsCommand(EnchantManager enchantManager) {
        this.enchantManager = enchantManager;
    }

    @Subcommand("add")
    @Syntax("<enchant> [level]")
    @CommandCompletion("@civenchants @nothing")
    @Description("Adds a custom enchant to the item in your main hand. The level may exceed the enchant's max.")
    public void add(Player player, String id, @Default("1") int level) {
        Optional<CustomEnchant> enchant = CivEnchantsAPI.getEnchant(id.toLowerCase());
        if (enchant.isEmpty()) {
            error(player, "No custom enchant called " + id + ".");
            return;
        }
        if (level < 1 || level > MAX_ADMIN_LEVEL) {
            error(player, "Level must be between 1 and " + MAX_ADMIN_LEVEL + ".");
            return;
        }
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.isEmpty()) {
            error(player, "Hold the item to enchant in your main hand.");
            return;
        }
        // An enchant already on the item may change level; anything new must fit the item
        if (!CivEnchantsAPI.hasEnchant(held, enchant.get())) {
            Optional<String> problem = CivEnchantsAPI.checkApplicable(held, enchant.get());
            if (problem.isPresent()) {
                error(player, problem.get() + ".");
                return;
            }
        }
        CivEnchantsAPI.setLevel(held, enchant.get(), level);
        player.sendMessage(Component.text("Added " + enchant.get().getDisplayName() + " "
            + EnchantStorage.roman(level) + " to your item.", NamedTextColor.GREEN));
    }

    @Subcommand("reload")
    @Description("Reloads the CivEnchants config")
    public void reload(CommandSender sender) {
        this.enchantManager.reload();
        sender.sendMessage(Component.text("Reloaded the CivEnchants config.", NamedTextColor.GREEN));
    }

    private static void error(CommandSender sender, String message) {
        sender.sendMessage(Component.text(message, NamedTextColor.RED));
    }
}
