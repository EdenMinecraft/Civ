package world.edenmc.civenchants;

import vg.civcraft.mc.civmodcore.ACivMod;
import world.edenmc.civenchants.commands.CivEnchantsCommandManager;
import world.edenmc.civenchants.enchant.EnchantManager;
import world.edenmc.civenchants.enchant.impl.CompactorEnchant;
import world.edenmc.civenchants.enchant.impl.FullStomachEnchant;
import world.edenmc.civenchants.enchant.impl.HeartsteelEnchant;
import world.edenmc.civenchants.listeners.AnvilListener;
import world.edenmc.civenchants.listeners.ClientResync;
import world.edenmc.civenchants.listeners.EnchantingTableListener;
import world.edenmc.civenchants.listeners.GrindstoneListener;

public class CivEnchantsPlugin extends ACivMod {

    private static CivEnchantsPlugin instance;

    private EnchantManager enchantManager;

    @Override
    public void onEnable() {
        super.onEnable();
        instance = this;

        CivEnchantsConfig config = new CivEnchantsConfig(this);
        config.reload();
        this.enchantManager = new EnchantManager(this, config);
        this.registerListener(this.enchantManager);

        // Enchants built into this plugin; other plugins use CivEnchantsAPI.registerEnchant
        this.enchantManager.register(this, new FullStomachEnchant());
        this.enchantManager.register(this, new HeartsteelEnchant());
        this.enchantManager.register(this, new CompactorEnchant());

        ClientResync resync = new ClientResync(this);
        this.registerListener(new EnchantingTableListener(config, this.getLogger(), resync));
        this.registerListener(new AnvilListener(config, resync));
        this.registerListener(new GrindstoneListener(resync));
        new CivEnchantsCommandManager(this, this.enchantManager);
    }

    @Override
    public void onDisable() {
        if (this.enchantManager != null) {
            this.enchantManager.shutdown();
        }
        super.onDisable();
    }

    public EnchantManager getEnchantManager() {
        return this.enchantManager;
    }

    public static CivEnchantsPlugin getInstance() {
        return instance;
    }
}
