package world.edenmc.admingift;

import world.edenmc.admingift.commands.GiftCommandManager;
import vg.civcraft.mc.civmodcore.ACivMod;

public class AdminGift extends ACivMod {

    private static AdminGift instance;

    private GiftConfig giftConfig;
    private RedeemedGifts redeemedGifts;
    private GiftCommandManager commandManager;

    @Override
    public void onEnable() {
        super.onEnable();
        instance = this;
        this.giftConfig = new GiftConfig(this);
        // parse() also saves the default config
        this.giftConfig.parse();
        this.redeemedGifts = new RedeemedGifts(this);
        this.commandManager = new GiftCommandManager(this);
        this.commandManager.init();
    }

    @Override
    public void onDisable() {
        if (this.commandManager != null) {
            this.commandManager.unregisterCommands();
        }
        super.onDisable();
    }

    public void reload() {
        // parse() reads the cached config, so pull the file from disk first
        this.reloadConfig();
        this.giftConfig.reset();
        this.giftConfig.parse();
    }

    public static AdminGift getInstance() {
        return instance;
    }

    public GiftConfig getGiftConfig() {
        return this.giftConfig;
    }

    public RedeemedGifts getRedeemedGifts() {
        return this.redeemedGifts;
    }
}
