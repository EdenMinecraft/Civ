package world.edenmc.admingift;

import java.time.LocalDate;
import org.jetbrains.annotations.Nullable;
import vg.civcraft.mc.civmodcore.inventory.items.ItemMap;

/**
 * A gift from the config that each player can redeem once.
 *
 * @param key        Identifier players type and that redemptions are stored under
 * @param items      Items handed out, never modified
 * @param message    MiniMessage text sent after redeeming, or null for the default
 * @param permission Extra permission needed to redeem, or null if anyone with admingift.redeem can
 * @param enabled    Whether the gift is switched on
 * @param dates      Days the gift can be redeemed on
 */
public record Gift(String key, ItemMap items, @Nullable String message, @Nullable String permission,
                   boolean enabled, GiftDates dates) {

    /**
     * @return Whether the gift is switched on and can be redeemed on the given day
     */
    public boolean isAvailable(LocalDate day) {
        return this.enabled && this.dates.includes(day);
    }

    /**
     * @return A fresh copy of the items, safe to hand to an inventory
     */
    public ItemMap copyItems() {
        return this.items.clone();
    }
}
