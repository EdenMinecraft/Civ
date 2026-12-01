package world.edenmc.civenchants.api;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import world.edenmc.civenchants.CivEnchantsPlugin;
import world.edenmc.civenchants.enchant.EnchantRegistry;
import world.edenmc.civenchants.enchant.EnchantRules;
import world.edenmc.civenchants.enchant.EnchantStorage;

/**
 * Entry point for other plugins. Add {@code depend: [CivEnchants]} to your plugin.yml and
 * {@code compileOnly(project(":plugins:civenchants-paper"))} to your build, then:
 *
 * <pre>{@code
 * public void onEnable() {
 *     CivEnchantsAPI.registerEnchant(this, new MyEnchant());
 * }
 * }</pre>
 *
 * <p>Enchants are dropped from the registry when their owning plugin disables, but stay stored on items
 * so they come back when the plugin does. All methods must be called on the main thread.
 */
public final class CivEnchantsAPI {

    private CivEnchantsAPI() {
    }

    // ---- Registration ----

    /**
     * Registers an enchant, loads its config and, if enabled, registers its event handlers under {@code owner}.
     *
     * @throws IllegalArgumentException if another enchant already uses the id
     * @throws IllegalStateException    if CivEnchants isn't enabled
     */
    public static void registerEnchant(@NotNull Plugin owner, @NotNull CustomEnchant enchant) {
        plugin().getEnchantManager().register(owner, enchant);
    }

    /** Unregisters an enchant and its event handlers. Items keep the stored enchant. */
    public static void unregisterEnchant(@NotNull CustomEnchant enchant) {
        plugin().getEnchantManager().unregister(enchant);
    }

    public static Optional<CustomEnchant> getEnchant(@NotNull String id) {
        return Optional.ofNullable(EnchantRegistry.get(id));
    }

    /** Every registered enchant, enabled or not, in lore order. */
    public static Collection<CustomEnchant> getRegisteredEnchants() {
        return EnchantRegistry.all();
    }

    // ---- Reading items ----

    /**
     * Every custom enchant id on the item with its level, including ids no plugin currently registers.
     * Use {@link #getEnchant(String)} to resolve them.
     */
    public static Map<String, Integer> getEnchants(ItemStack item) {
        return EnchantStorage.getEnchants(item);
    }

    /** Level of the enchant on the item, or 0 when absent. */
    public static int getLevel(ItemStack item, @NotNull CustomEnchant enchant) {
        return EnchantStorage.getLevel(item, enchant.getId());
    }

    public static boolean hasEnchant(ItemStack item, @NotNull CustomEnchant enchant) {
        return getLevel(item, enchant) > 0;
    }

    public static boolean hasAnyEnchant(ItemStack item) {
        return EnchantStorage.hasAny(item);
    }

    // ---- Modifying items ----

    /**
     * Why the enchant can't be added to the item, or empty if it can: the item type doesn't take it, or it
     * conflicts with a custom or vanilla enchant already on the item. Books take any enchant.
     */
    public static Optional<String> checkApplicable(@NotNull ItemStack item, @NotNull CustomEnchant enchant) {
        return Optional.ofNullable(EnchantRules.checkApplicable(item, enchant));
    }

    /**
     * Adds the enchant the way gameplay would: the level is capped at the enchant's max, the enchant must be
     * enabled and {@link #checkApplicable applicable}, and an existing higher level is kept.
     *
     * @return whether the item changed
     */
    public static boolean applyEnchant(@NotNull ItemStack item, @NotNull CustomEnchant enchant, int level) {
        int current = getLevel(item, enchant);
        int target = Math.min(level, enchant.getMaxLevel());
        if (!enchant.isEnabled() || target <= current) {
            return false;
        }
        if (current == 0 && EnchantRules.checkApplicable(item, enchant) != null) {
            return false;
        }
        EnchantStorage.setLevel(item, enchant.getId(), target);
        return true;
    }

    /** Sets the enchant to exactly this level with no checks; 0 or less removes it. */
    public static void setLevel(@NotNull ItemStack item, @NotNull CustomEnchant enchant, int level) {
        EnchantStorage.setLevel(item, enchant.getId(), level);
    }

    /** Removes the enchant, also when no plugin currently registers that id. */
    public static void removeEnchant(@NotNull ItemStack item, @NotNull String id) {
        EnchantStorage.setLevel(item, id, 0);
    }

    public static void clearEnchants(@NotNull ItemStack item) {
        EnchantStorage.clear(item);
    }

    private static CivEnchantsPlugin plugin() {
        CivEnchantsPlugin plugin = CivEnchantsPlugin.getInstance();
        if (plugin == null || !plugin.isEnabled()) {
            throw new IllegalStateException("CivEnchants is not enabled; add it to your plugin.yml depend list");
        }
        return plugin;
    }
}
