package world.edenmc.admingift;

import java.util.Set;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import vg.civcraft.mc.civmodcore.players.settings.PlayerSettingAPI;
import vg.civcraft.mc.civmodcore.players.settings.impl.collection.SetSetting;

/**
 * Remembers which gift keys each player has redeemed, stored through CivModCore's player settings.
 */
public final class RedeemedGifts {

    private final SetSetting<String> redeemed;

    public RedeemedGifts(AdminGift plugin) {
        this.redeemed = new SetSetting<>(plugin, "Redeemed gifts", "adminGiftRedeemed",
            new ItemStack(Material.CHEST), "Gift keys this player has already redeemed", String.class);
        // No menu: players must not be able to edit their own redemptions
        PlayerSettingAPI.registerSetting(this.redeemed, null);
    }

    public boolean hasRedeemed(UUID player, String key) {
        return this.redeemed.contains(player, key);
    }

    public Set<String> getRedeemed(UUID player) {
        return this.redeemed.getValue(player);
    }

    public void markRedeemed(UUID player, String key) {
        this.redeemed.addElement(player, key);
        // Settings only autosave periodically; write now so a crash cannot hand the gift out twice
        PlayerSettingAPI.saveAllAsync();
    }

    /**
     * @return Whether the player had redeemed the gift
     */
    public boolean reset(UUID player, String key) {
        boolean removed = this.redeemed.removeElement(player, key);
        if (removed) {
            PlayerSettingAPI.saveAllAsync();
        }
        return removed;
    }
}
