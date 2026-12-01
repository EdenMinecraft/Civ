package world.edenmc.civenchants.listeners;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.inventory.view.AnvilView;
import world.edenmc.civenchants.CivEnchantsConfig;
import world.edenmc.civenchants.api.CustomEnchant;
import world.edenmc.civenchants.enchant.EnchantRegistry;
import world.edenmc.civenchants.enchant.EnchantRules;
import world.edenmc.civenchants.enchant.EnchantStorage;

/**
 * Combines custom enchants in an anvil, the way vanilla combines its own.
 *
 * <p>The custom enchants on the right item move onto the left one. The right item must be an enchanted book
 * or the same type as the left. Equal levels combine into the next level up to the enchant's max; otherwise
 * the higher level wins. Enchants that are disabled, don't fit the item or conflict with something already
 * on it are skipped. Whatever vanilla does at the same time (repairing, combining vanilla enchants,
 * renaming) is kept, and custom levels gained add to the cost.
 */
public class AnvilListener implements Listener {

    private final CivEnchantsConfig config;
    private final ClientResync resync;

    public AnvilListener(CivEnchantsConfig config, ClientResync resync) {
        this.config = config;
        this.resync = resync;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepare(PrepareAnvilEvent event) {
        AnvilInventory inventory = event.getInventory();
        ItemStack left = inventory.getFirstItem();
        ItemStack right = inventory.getSecondItem();
        if (left == null || left.isEmpty() || right == null || right.isEmpty()) {
            return;
        }
        // Without incoming custom enchants vanilla's result is a copy of the left item, so its enchants carry over
        Map<String, Integer> incoming = EnchantStorage.getEnchants(right);
        if (incoming.isEmpty()) {
            return;
        }
        if (right.getType() != Material.ENCHANTED_BOOK && right.getType() != left.getType()) {
            return;
        }

        AnvilView view = event.getView();
        ItemStack vanillaResult = event.getResult();
        boolean vanillaHandled = vanillaResult != null && !vanillaResult.isEmpty();
        ItemStack result = vanillaHandled ? vanillaResult.clone() : left.clone();
        int cost = vanillaHandled ? view.getRepairCost() : 0;
        boolean applied = false;

        for (Map.Entry<String, Integer> entry : incoming.entrySet()) {
            CustomEnchant enchant = EnchantRegistry.get(entry.getKey());
            if (enchant == null || !enchant.isEnabled()) {
                continue;
            }
            int current = enchant.getLevel(result);
            if (current == 0 && EnchantRules.checkApplicable(result, enchant) != null) {
                continue;
            }
            int offered = entry.getValue();
            int level = Math.min(enchant.getMaxLevel(), current == offered ? offered + 1 : Math.max(current, offered));
            if (level <= current) {
                continue;
            }
            EnchantStorage.setLevel(result, enchant.getId(), level);
            cost += level * this.config.getAnvilCostPerLevel();
            applied = true;
        }

        if (!applied) {
            // Leave vanilla's result, or its lack of one, alone
            return;
        }
        if (!vanillaHandled) {
            // Vanilla's rename and prior work penalty only happen when it made a result itself
            cost += this.applyRename(result, view.getRenameText());
            cost += this.applyPriorWorkPenalty(result, left, right);
        }
        event.setResult(result);
        view.setRepairCost(Math.max(1, cost));

        // The client works out its own result and cost from vanilla rules whenever the anvil's slots change on
        // its side, and the server won't resend a result or cost it has already sent
        for (HumanEntity viewer : event.getViewers()) {
            if (viewer instanceof Player player) {
                this.resync.schedule(player, InventoryType.ANVIL);
            }
        }
    }

    private int applyRename(ItemStack result, String renameText) {
        if (renameText == null || renameText.isBlank()) {
            return 0;
        }
        ItemMeta meta = result.getItemMeta();
        String current = meta.hasDisplayName()
            ? PlainTextComponentSerializer.plainText().serialize(meta.displayName())
            : null;
        if (renameText.equals(current)) {
            return 0;
        }
        meta.displayName(Component.text(renameText));
        result.setItemMeta(meta);
        return 1;
    }

    /** Mirrors vanilla's growing cost for repeatedly worked items. */
    private int applyPriorWorkPenalty(ItemStack result, ItemStack left, ItemStack right) {
        int leftCost = left.getItemMeta() instanceof Repairable repairable ? repairable.getRepairCost() : 0;
        int rightCost = right.getItemMeta() instanceof Repairable repairable ? repairable.getRepairCost() : 0;
        if (result.getItemMeta() instanceof Repairable repairable) {
            repairable.setRepairCost(Math.max(leftCost, rightCost) * 2 + 1);
            result.setItemMeta(repairable);
        }
        return leftCost + rightCost;
    }
}
