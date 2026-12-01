package world.edenmc.civenchants.enchant;

import java.util.Map;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import world.edenmc.civenchants.api.CustomEnchant;

/**
 * Whether an enchant may be added to an item.
 */
public final class EnchantRules {

    private EnchantRules() {
    }

    /**
     * @return null if the enchant can go on the item, otherwise a player-facing reason it can't.
     */
    public static @Nullable String checkApplicable(@NotNull ItemStack item, @NotNull CustomEnchant enchant) {
        if (!isBook(item.getType()) && !enchant.canEnchant(item.getType())) {
            return enchant.getDisplayName() + " can't go on this item";
        }
        for (Map.Entry<String, Integer> entry : EnchantStorage.getEnchants(item).entrySet()) {
            CustomEnchant other = EnchantRegistry.get(entry.getKey());
            if (other != null && other != enchant && enchant.conflictsWith(other)) {
                return enchant.getDisplayName() + " conflicts with " + other.getDisplayName();
            }
        }
        ItemMeta meta = item.getItemMeta();
        for (Enchantment vanilla : enchant.conflictingVanillaEnchants()) {
            boolean present = meta != null && (meta.hasEnchant(vanilla)
                || (meta instanceof EnchantmentStorageMeta stored && stored.hasStoredEnchant(vanilla)));
            if (present) {
                return enchant.getDisplayName() + " conflicts with a vanilla enchantment on this item";
            }
        }
        return null;
    }

    /** Books take any enchant; a plain book turns into an enchanted book at the enchanting table. */
    public static boolean isBook(@NotNull Material material) {
        return material == Material.BOOK || material == Material.ENCHANTED_BOOK;
    }
}
