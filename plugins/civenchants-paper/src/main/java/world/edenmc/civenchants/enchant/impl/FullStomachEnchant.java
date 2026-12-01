package world.edenmc.civenchants.enchant.impl;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import world.edenmc.civenchants.api.CustomEnchant;

/**
 * Stops the wearer's food level from going down while any worn armor piece has this enchant.
 *
 * <p>Saturation still drains as normal; only the food bar itself is held, so the player never starves but
 * can still eat to refill saturation.
 */
public class FullStomachEnchant extends CustomEnchant {

    public FullStomachEnchant() {
        super("full_stomach", "Full Stomach", "Prevents losing hunger", 1);
    }

    @Override
    public boolean canEnchant(@NotNull Material material) {
        return Tag.ITEMS_CHEST_ARMOR.isTagged(material);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFoodLevelChange(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getFoodLevel() >= player.getFoodLevel()) {
            return;
        }
        if (this.isWorn(player)) {
            event.setCancelled(true);
        }
    }

    private boolean isWorn(Player player) {
        for (ItemStack armor : player.getInventory().getArmorContents()) {
            if (this.getLevel(armor) > 0) {
                return true;
            }
        }
        return false;
    }
}
