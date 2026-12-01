package world.edenmc.civenchants.api;

import java.util.OptionalDouble;
import java.util.Set;
import java.util.regex.Pattern;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import world.edenmc.civenchants.enchant.EnchantStorage;

/**
 * A custom enchantment. Extend this, put the enchant's behaviour in Bukkit {@code @EventHandler} methods
 * and register it with {@link CivEnchantsAPI#registerEnchant}. Its handlers are registered under the
 * owning plugin, and only while the enchant is enabled in the CivEnchants config.
 *
 * <p>Settings are read from {@code enchants.<id>} in the CivEnchants config: {@code enabled},
 * {@code max-level}, {@code table-weight} and {@code table-chance} for every enchant, plus anything read in
 * {@link #loadSettings}.
 */
public abstract class CustomEnchant implements Listener {

    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_]+");

    private final String id;
    private final String displayName;
    private final String description;

    private boolean enabled = true;
    private int maxLevel;
    private int tableWeight = 1;
    private OptionalDouble tableChance = OptionalDouble.empty();
    private boolean active;

    /**
     * @param id              unique id, lowercase letters, digits and underscores. It's stored on items, so
     *                        changing it later strips the enchant from existing items.
     * @param displayName     name shown in item lore
     * @param description     short player-facing explanation
     * @param defaultMaxLevel max level when the config doesn't set one
     */
    protected CustomEnchant(@NotNull String id, @NotNull String displayName, @NotNull String description,
                            int defaultMaxLevel) {
        if (!ID_PATTERN.matcher(id).matches()) {
            throw new IllegalArgumentException("Custom enchant id must match " + ID_PATTERN.pattern() + ": " + id);
        }
        this.id = id;
        this.displayName = displayName;
        this.description = description;
        this.maxLevel = Math.max(1, defaultMaxLevel);
    }

    /** Whether this enchant may go on an item of the given type. Enchanted books are always allowed. */
    public abstract boolean canEnchant(@NotNull Material material);

    /** Ids of other custom enchants this one can't share an item with. Checked in both directions. */
    public Set<String> conflictingCustomEnchants() {
        return Set.of();
    }

    /** Vanilla enchants this one can't share an item with. */
    public Set<Enchantment> conflictingVanillaEnchants() {
        return Set.of();
    }

    @ApiStatus.Internal
    public final void load(@NotNull ConfigurationSection section) {
        this.enabled = section.getBoolean("enabled", true);
        this.maxLevel = Math.max(1, section.getInt("max-level", this.maxLevel));
        this.tableWeight = Math.max(0, section.getInt("table-weight", 1));
        this.tableChance = section.isSet("table-chance")
            ? OptionalDouble.of(Math.clamp(section.getDouble("table-chance"), 0.0, 1.0))
            : OptionalDouble.empty();
        this.loadSettings(section);
    }

    @ApiStatus.Internal
    public final void activate(@NotNull Plugin owner) {
        if (!this.active) {
            this.active = true;
            this.onActivate(owner);
        }
    }

    @ApiStatus.Internal
    public final void deactivate() {
        if (this.active) {
            this.active = false;
            this.onDeactivate();
        }
    }

    /** Level of this enchant on the item, or 0 when absent. */
    public final int getLevel(ItemStack item) {
        return EnchantStorage.getLevel(item, this.id);
    }

    public boolean conflictsWith(@NotNull CustomEnchant other) {
        return this.conflictingCustomEnchants().contains(other.id) || other.conflictingCustomEnchants().contains(this.id);
    }

    public String getId() {
        return this.id;
    }

    public String getDisplayName() {
        return this.displayName;
    }

    public String getDescription() {
        return this.description;
    }

    public boolean isEnabled() {
        return this.enabled;
    }

    public int getMaxLevel() {
        return this.maxLevel;
    }

    /**
     * Relative odds of being the enchant a table guarantees on items vanilla can't enchant; 0 means the enchant
     * never comes from a table.
     */
    public int getTableWeight() {
        return this.tableWeight;
    }

    /**
     * Chance from 0 to 1 that an enchanting table adds this enchant to an item vanilla can enchant, or empty
     * to use the config's {@code enchanting-table.chance}.
     */
    public OptionalDouble getTableChance() {
        return this.tableChance;
    }

    /** Reads enchant specific settings. Called on enable and on every reload, after the common settings. */
    protected void loadSettings(@NotNull ConfigurationSection section) {
    }

    /**
     * Called when the enchant starts working: when it's registered or reloaded while enabled. Its event
     * handlers are already registered. Start any repeating tasks here, scheduled under {@code owner}.
     */
    protected void onActivate(@NotNull Plugin owner) {
    }

    /**
     * Called when the enchant stops working: before every reload, and when it's disabled, unregistered or its
     * owner disables. Cancel tasks and undo any lasting effects on players here.
     */
    protected void onDeactivate() {
    }
}
