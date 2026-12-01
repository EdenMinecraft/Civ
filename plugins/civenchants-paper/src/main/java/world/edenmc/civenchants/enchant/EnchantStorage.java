package world.edenmc.civenchants.enchant;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;
import world.edenmc.civenchants.api.CustomEnchant;

/**
 * Reads and writes custom enchants on items.
 *
 * <p>Enchants live in the item's persistent data as a nested container of {@code id -> level}; that is the
 * source of truth. The lore lines naming them are derived from it and kept at the top of the lore, with the
 * number of lines this plugin owns stored alongside so they can be replaced without touching other lore.
 */
public final class EnchantStorage {

    private static final String NAMESPACE = "civenchants";
    private static final NamespacedKey ENCHANTS_KEY = new NamespacedKey(NAMESPACE, "enchants");
    private static final NamespacedKey LORE_LINES_KEY = new NamespacedKey(NAMESPACE, "lore_lines");
    private static final NamespacedKey GLINT_KEY = new NamespacedKey(NAMESPACE, "glint");

    private static final int[] ROMAN_VALUES = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
    private static final String[] ROMAN_SYMBOLS = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};

    private EnchantStorage() {
    }

    /** Raw stored enchants, including ids no longer registered. */
    public static Map<String, Integer> getEnchants(ItemStack item) {
        if (item == null || item.isEmpty() || !item.hasItemMeta()) {
            return Map.of();
        }
        PersistentDataContainer container = item.getItemMeta().getPersistentDataContainer()
            .get(ENCHANTS_KEY, PersistentDataType.TAG_CONTAINER);
        if (container == null) {
            return Map.of();
        }
        Map<String, Integer> enchants = new LinkedHashMap<>();
        for (NamespacedKey key : container.getKeys()) {
            Integer level = container.get(key, PersistentDataType.INTEGER);
            if (level != null && level > 0) {
                enchants.put(key.getKey(), level);
            }
        }
        return enchants;
    }

    public static int getLevel(ItemStack item, String id) {
        return getEnchants(item).getOrDefault(id, 0);
    }

    public static boolean hasAny(ItemStack item) {
        return !getEnchants(item).isEmpty();
    }

    /** Replaces every custom enchant on the item and refreshes its lore and glint. */
    public static void setEnchants(@NotNull ItemStack item, @NotNull Map<String, Integer> enchants) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        Map<String, Integer> sorted = sortByRegistry(enchants);
        if (sorted.isEmpty()) {
            pdc.remove(ENCHANTS_KEY);
        } else {
            PersistentDataContainer container = pdc.getAdapterContext().newPersistentDataContainer();
            sorted.forEach((id, level) -> container.set(new NamespacedKey(NAMESPACE, id), PersistentDataType.INTEGER, level));
            pdc.set(ENCHANTS_KEY, PersistentDataType.TAG_CONTAINER, container);
        }

        updateLore(meta, sorted);
        updateGlint(item.getType(), meta, !sorted.isEmpty());
        item.setItemMeta(meta);
    }

    public static void setLevel(@NotNull ItemStack item, @NotNull String id, int level) {
        Map<String, Integer> enchants = new LinkedHashMap<>(getEnchants(item));
        if (level <= 0) {
            enchants.remove(id);
        } else {
            enchants.put(id, level);
        }
        setEnchants(item, enchants);
    }

    public static void clear(@NotNull ItemStack item) {
        setEnchants(item, Map.of());
    }

    public static Component describe(String id, int level) {
        CustomEnchant enchant = EnchantRegistry.get(id);
        String name = enchant != null ? enchant.getDisplayName() : id;
        boolean showLevel = level > 1 || (enchant != null && enchant.getMaxLevel() > 1);
        return Component.text(showLevel ? name + " " + roman(level) : name, NamedTextColor.GRAY)
            .decoration(TextDecoration.ITALIC, false);
    }

    public static String roman(int number) {
        if (number <= 0 || number > 3999) {
            return Integer.toString(number);
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < ROMAN_VALUES.length; i++) {
            out.append(ROMAN_SYMBOLS[i].repeat(number / ROMAN_VALUES[i]));
            number %= ROMAN_VALUES[i];
        }
        return out.toString();
    }

    private static Map<String, Integer> sortByRegistry(Map<String, Integer> enchants) {
        Map<String, Integer> sorted = new LinkedHashMap<>();
        for (CustomEnchant enchant : EnchantRegistry.all()) {
            Integer level = enchants.get(enchant.getId());
            if (level != null && level > 0) {
                sorted.put(enchant.getId(), level);
            }
        }
        // Keep enchants that were removed from the registry, so a config mistake doesn't strip them off items
        enchants.forEach((id, level) -> {
            if (level != null && level > 0) {
                sorted.putIfAbsent(id, level);
            }
        });
        return sorted;
    }

    private static void updateLore(ItemMeta meta, Map<String, Integer> enchants) {
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        List<Component> lore = meta.hasLore() ? new ArrayList<>(meta.lore()) : new ArrayList<>();
        int owned = pdc.getOrDefault(LORE_LINES_KEY, PersistentDataType.INTEGER, 0);
        lore.subList(0, Math.min(owned, lore.size())).clear();

        List<Component> lines = new ArrayList<>();
        enchants.forEach((id, level) -> lines.add(describe(id, level)));
        lore.addAll(0, lines);

        meta.lore(lore.isEmpty() ? null : lore);
        if (lines.isEmpty()) {
            pdc.remove(LORE_LINES_KEY);
        } else {
            pdc.set(LORE_LINES_KEY, PersistentDataType.INTEGER, lines.size());
        }
    }

    private static void updateGlint(Material type, ItemMeta meta, boolean hasEnchants) {
        if (EnchantRules.isBook(type)) {
            return;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        boolean weSetGlint = pdc.has(GLINT_KEY);
        if (hasEnchants && !meta.hasEnchants() && !meta.hasEnchantmentGlintOverride()) {
            meta.setEnchantmentGlintOverride(true);
            pdc.set(GLINT_KEY, PersistentDataType.BOOLEAN, true);
        } else if (!hasEnchants && weSetGlint) {
            // Only undo a glint we added ourselves
            meta.setEnchantmentGlintOverride(null);
            pdc.remove(GLINT_KEY);
        }
    }
}
