package world.edenmc.civenchants;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import vg.civcraft.mc.civmodcore.config.ConfigParser;

/** CivEnchants' config. {@code debug} is parsed by {@link ConfigParser} itself. */
public class CivEnchantsConfig extends ConfigParser {

    private static final double DEFAULT_TABLE_CHANCE = 0.1;
    private static final Enchantment DEFAULT_CUSTOM_ONLY_HINT = Enchantment.UNBREAKING;
    private static final int DEFAULT_ANVIL_COST_PER_LEVEL = 3;

    private double tableChance = DEFAULT_TABLE_CHANCE;
    private Enchantment customOnlyHint = DEFAULT_CUSTOM_ONLY_HINT;
    private int anvilCostPerLevel = DEFAULT_ANVIL_COST_PER_LEVEL;
    private ConfigurationSection enchants = new MemoryConfiguration();

    public CivEnchantsConfig(Plugin plugin) {
        super(plugin);
    }

    /** Reads the config file from disk again and parses it from scratch. */
    public void reload() {
        // ConfigParser only reads whatever config is already loaded
        this.plugin.reloadConfig();
        this.reset();
        this.parse();
    }

    @Override
    public void reset() {
        super.reset();
        this.tableChance = DEFAULT_TABLE_CHANCE;
        this.customOnlyHint = DEFAULT_CUSTOM_ONLY_HINT;
        this.anvilCostPerLevel = DEFAULT_ANVIL_COST_PER_LEVEL;
        this.enchants = new MemoryConfiguration();
    }

    /** Chance from 0 to 1 that an enchanting table also adds a custom enchant. */
    public double getTableChance() {
        return this.tableChance;
    }

    /** Vanilla enchant the table shows as the hint for items only custom enchants fit. */
    public Enchantment getCustomOnlyHint() {
        return this.customOnlyHint;
    }

    /** Experience levels an anvil charges per custom enchant level it applies. */
    public int getAnvilCostPerLevel() {
        return this.anvilCostPerLevel;
    }

    /** The enchant's own settings, or an empty section if it has none. */
    public @NotNull ConfigurationSection getEnchantSection(String id) {
        ConfigurationSection section = this.enchants.getConfigurationSection(id);
        return section != null ? section : new MemoryConfiguration();
    }

    @Override
    protected boolean parseInternal(ConfigurationSection config) {
        this.tableChance = Math.clamp(config.getDouble("enchanting-table.chance", DEFAULT_TABLE_CHANCE), 0.0, 1.0);
        this.customOnlyHint = this.parseCustomOnlyHint(config.getString("enchanting-table.custom-only-hint",
            DEFAULT_CUSTOM_ONLY_HINT.getKey().toString()));
        this.anvilCostPerLevel = Math.max(0, config.getInt("anvil.cost-per-level", DEFAULT_ANVIL_COST_PER_LEVEL));
        ConfigurationSection enchants = config.getConfigurationSection("enchants");
        this.enchants = enchants != null ? enchants : new MemoryConfiguration();
        return true;
    }

    private Enchantment parseCustomOnlyHint(String value) {
        NamespacedKey key = NamespacedKey.fromString(value.toLowerCase());
        Enchantment enchantment = key == null ? null
            : RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(key);
        if (enchantment == null) {
            this.logger.warning("Unknown enchanting-table.custom-only-hint '" + value + "', using "
                + DEFAULT_CUSTOM_ONLY_HINT.getKey());
            return DEFAULT_CUSTOM_ONLY_HINT;
        }
        return enchantment;
    }
}
