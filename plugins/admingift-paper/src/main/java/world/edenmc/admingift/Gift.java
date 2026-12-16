package world.edenmc.admingift;

import org.jetbrains.annotations.Nullable;
import vg.civcraft.mc.civmodcore.inventory.items.ItemMap;

/**
 * A gift from the config that each player can redeem once.
 *
 * @param key        Identifier players type and that redemptions are stored under
 * @param items      Items handed out, never modified
 * @param message    MiniMessage text sent after redeeming, or null for the default
 * @param permission Extra permission needed to redeem, or null if anyone with admingift.redeem can
 */
public record Gift(String key, ItemMap items, @Nullable String message, @Nullable String permission) {

    /**
     * @return A fresh copy of the items, safe to hand to an inventory
     */
    public ItemMap copyItems() {
        return this.items.clone();
    }
}
