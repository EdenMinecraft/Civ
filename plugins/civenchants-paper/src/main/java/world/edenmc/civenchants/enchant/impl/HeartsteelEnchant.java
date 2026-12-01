package world.edenmc.civenchants.enchant.impl;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import world.edenmc.civenchants.api.CustomEnchant;

/**
 * Raises the max health of a player holding a Heartsteel shield in their off-hand. A shield in the main hand
 * does nothing.
 *
 * <p>The bonus is a transient attribute modifier on the player, not on the shield, so it's never saved with
 * the player and disappears as soon as the enchant is disabled. It's recalculated whenever the off-hand slot
 * changes.
 */
public class HeartsteelEnchant extends CustomEnchant {

    private static final NamespacedKey MODIFIER_KEY = new NamespacedKey("civenchants", "heartsteel");
    private static final int OFF_HAND_SLOT = 40;

    private double healthPerLevel = 2.0;

    public HeartsteelEnchant() {
        super("heartsteel", "Heartsteel", "Adds additional hearts whilst equipped", 4);
    }

    @Override
    public boolean canEnchant(@NotNull Material material) {
        return material == Material.SHIELD;
    }

    /**
     * Fires after any slot's contents change, whatever the cause: clicks, drags, swapping hands, drops,
     * breaks, pickups, commands and other plugins.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onSlotChange(PlayerInventorySlotChangeEvent event) {
        if (event.getSlot() == OFF_HAND_SLOT) {
            this.update(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        this.update(event.getPlayer());
    }

    /** Respawning resets attribute modifiers. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerPostRespawnEvent event) {
        this.update(event.getPlayer());
    }

    @Override
    protected void loadSettings(@NotNull ConfigurationSection section) {
        this.healthPerLevel = Math.max(0, section.getDouble("health-per-level", this.healthPerLevel));
    }

    @Override
    protected void onActivate(@NotNull Plugin owner) {
        // Players already online when the enchant is registered or reloaded
        Bukkit.getOnlinePlayers().forEach(this::update);
    }

    @Override
    protected void onDeactivate() {
        Bukkit.getOnlinePlayers().forEach(player -> this.setBonus(player, 0));
    }

    private void update(Player player) {
        int level = this.getLevel(player.getInventory().getItemInOffHand());
        this.setBonus(player, level * this.healthPerLevel);
    }

    private void setBonus(Player player, double amount) {
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth == null) {
            return;
        }
        AttributeModifier existing = maxHealth.getModifier(MODIFIER_KEY);
        if (existing != null && existing.getAmount() == amount) {
            return;
        }
        if (existing != null) {
            maxHealth.removeModifier(MODIFIER_KEY);
        }
        if (amount > 0) {
            maxHealth.addTransientModifier(new AttributeModifier(MODIFIER_KEY, amount,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
        }
    }
}
