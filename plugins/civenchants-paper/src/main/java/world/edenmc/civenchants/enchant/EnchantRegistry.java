package world.edenmc.civenchants.enchant;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import world.edenmc.civenchants.api.CustomEnchant;

/**
 * All known custom enchants by id, with the plugin that registered each. Registration order is the order
 * they're listed in item lore.
 */
public final class EnchantRegistry {

    private record Registration(CustomEnchant enchant, Plugin owner) {
    }

    private static final Map<String, Registration> ENCHANTS = new LinkedHashMap<>();

    private EnchantRegistry() {
    }

    public static void register(@NotNull CustomEnchant enchant, @NotNull Plugin owner) {
        Registration existing = ENCHANTS.putIfAbsent(enchant.getId(), new Registration(enchant, owner));
        if (existing != null) {
            throw new IllegalArgumentException("Custom enchant id " + enchant.getId() + " is already registered by "
                + existing.owner().getName());
        }
    }

    public static @Nullable CustomEnchant unregister(@NotNull String id) {
        Registration removed = ENCHANTS.remove(id);
        return removed != null ? removed.enchant() : null;
    }

    public static @Nullable CustomEnchant get(@NotNull String id) {
        Registration registration = ENCHANTS.get(id);
        return registration != null ? registration.enchant() : null;
    }

    public static @Nullable Plugin getOwner(@NotNull CustomEnchant enchant) {
        Registration registration = ENCHANTS.get(enchant.getId());
        return registration != null && registration.enchant() == enchant ? registration.owner() : null;
    }

    public static Collection<CustomEnchant> all() {
        return ENCHANTS.values().stream().map(Registration::enchant).toList();
    }

    public static List<CustomEnchant> ownedBy(@NotNull Plugin owner) {
        return ENCHANTS.values().stream().filter(r -> r.owner().equals(owner)).map(Registration::enchant).toList();
    }

    public static void clear() {
        ENCHANTS.clear();
    }
}
