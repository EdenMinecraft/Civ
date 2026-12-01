package world.edenmc.civenchants.listeners;

import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.inventory.GrindstoneInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Repairable;
import world.edenmc.civenchants.enchant.EnchantStorage;

/**
 * Makes the grindstone strip custom enchants the way it strips vanilla ones.
 *
 * <p>Custom enchants live in the item's persistent data, which vanilla copies onto the grindstone's result
 * untouched, so they're cleared from whatever vanilla produces. Vanilla also refuses to grind a lone item with
 * no vanilla enchants; one carrying custom enchants gets a result here instead. Custom enchants give no
 * experience when ground off.
 */
public class GrindstoneListener implements Listener {

    private final ClientResync resync;

    public GrindstoneListener(ClientResync resync) {
        this.resync = resync;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepare(PrepareGrindstoneEvent event) {
        GrindstoneInventory inventory = event.getInventory();
        ItemStack upper = inventory.getUpperItem();
        ItemStack lower = inventory.getLowerItem();
        if (!EnchantStorage.hasAny(upper) && !EnchantStorage.hasAny(lower)) {
            return;
        }

        ItemStack vanillaResult = event.getResult();
        ItemStack result;
        if (vanillaResult != null && !vanillaResult.isEmpty()) {
            if (!EnchantStorage.hasAny(vanillaResult)) {
                return;
            }
            result = vanillaResult.clone();
            EnchantStorage.clear(result);
        } else {
            result = this.grindLoneItem(upper, lower);
            if (result == null) {
                return;
            }
        }
        event.setResult(result);

        // The client predicts the result from vanilla rules: it would show the custom enchant lore still on the
        // item, or no result at all for an item with only custom enchants
        for (HumanEntity viewer : event.getViewers()) {
            if (viewer instanceof Player player) {
                this.resync.schedule(player, InventoryType.GRINDSTONE);
            }
        }
    }

    /**
     * The result for a single item that vanilla wouldn't grind because it has no vanilla enchants, or null if
     * there isn't exactly one such item with custom enchants. Like vanilla, its prior work penalty is reset.
     */
    private ItemStack grindLoneItem(ItemStack upper, ItemStack lower) {
        boolean hasUpper = upper != null && !upper.isEmpty();
        boolean hasLower = lower != null && !lower.isEmpty();
        if (hasUpper == hasLower) {
            // Vanilla merges two items itself whenever it can; if it gave no result, there isn't one
            return null;
        }
        ItemStack item = hasUpper ? upper : lower;
        if (item.getAmount() > 1 || !EnchantStorage.hasAny(item)) {
            return null;
        }
        ItemStack result = item.clone();
        EnchantStorage.clear(result);
        if (result.getItemMeta() instanceof Repairable repairable) {
            repairable.setRepairCost(0);
            result.setItemMeta(repairable);
        }
        return result;
    }
}
