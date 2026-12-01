package world.edenmc.civenchants.enchant;

import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import world.edenmc.civenchants.CivEnchantsConfig;
import world.edenmc.civenchants.api.CustomEnchant;

/**
 * Registers custom enchants and keeps each one's config, event handlers and activation in step with the
 * config and with its owning plugin.
 */
public class EnchantManager implements Listener {

    private final Plugin plugin;
    private final CivEnchantsConfig config;

    public EnchantManager(Plugin plugin, CivEnchantsConfig config) {
        this.plugin = plugin;
        this.config = config;
    }

    /**
     * Registers the enchant under its owner, loads its config and, if it's enabled, activates it.
     *
     * @throws IllegalArgumentException if another enchant already uses the id
     */
    public void register(@NotNull Plugin owner, @NotNull CustomEnchant enchant) {
        EnchantRegistry.register(enchant, owner);
        this.activate(enchant);
    }

    /** Deactivates and unregisters the enchant. Items keep the stored enchant. */
    public void unregister(@NotNull CustomEnchant enchant) {
        if (EnchantRegistry.getOwner(enchant) != null) {
            enchant.deactivate();
            HandlerList.unregisterAll(enchant);
            EnchantRegistry.unregister(enchant.getId());
        }
    }

    /** Reloads the config from disk and reapplies it to every registered enchant. */
    public void reload() {
        this.config.reload();
        EnchantRegistry.all().forEach(this::activate);
    }

    /** Deactivates and forgets every enchant, for when CivEnchants disables. */
    public void shutdown() {
        EnchantRegistry.all().forEach(CustomEnchant::deactivate);
        EnchantRegistry.clear();
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        // Bukkit already drops the owner's handlers and tasks; undo lasting effects and forget its enchants so
        // the ids can be registered again
        for (CustomEnchant enchant : EnchantRegistry.ownedBy(event.getPlugin())) {
            enchant.deactivate();
            EnchantRegistry.unregister(enchant.getId());
        }
    }

    /**
     * Loads the enchant's config and, if it's enabled, registers its handlers and activates it under its
     * owner. Any previous activation is undone first, so this also serves as a reload.
     */
    private void activate(CustomEnchant enchant) {
        enchant.deactivate();
        HandlerList.unregisterAll(enchant);
        enchant.load(this.config.getEnchantSection(enchant.getId()));
        Plugin owner = EnchantRegistry.getOwner(enchant);
        if (enchant.isEnabled() && owner != null && owner.isEnabled()) {
            this.plugin.getServer().getPluginManager().registerEvents(enchant, owner);
            enchant.activate(owner);
        }
    }
}
