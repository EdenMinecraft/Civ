package com.github.longboyy.repelshitters;

import isaac.bastion.Bastion;
import isaac.bastion.BastionBlock;
import isaac.bastion.Permissions;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import vg.civcraft.mc.namelayer.NameLayerAPI;
import vg.civcraft.mc.namelayer.permission.PermissionType;

/**
 * The only class that touches Bastion's API. Bastion is a soft dependency, so this class must only be
 * loaded (constructed) when the Bastion plugin is enabled; everything else goes through a nullable
 * reference to it.
 */
public final class BastionHook {

    private final RepelShitters plugin;

    public BastionHook(RepelShitters plugin) {
        this.plugin = plugin;
    }

    public boolean hasBlockingBastions(Location loc) {
        return !Bastion.getBastionManager().getBlockingBastions(loc).isEmpty();
    }

    /**
     * Classifies the strictest bastion tier at a location that is hostile to the given pilot.
     */
    public HappyGhastManager.GhastBastionTier classifyHostileTier(Player pilot, Location loc) {
        Set<BastionBlock> bastions = Bastion.getBastionManager().getBlockingBastions(loc);
        if (bastions.isEmpty()) return HappyGhastManager.GhastBastionTier.NONE;

        HappyGhastManager.GhastBastionTier result = HappyGhastManager.GhastBastionTier.NONE;
        for (BastionBlock bastion : bastions) {
            // Skip friendly bastions
            if (NameLayerAPI.getGroupManager().hasAccess(bastion.getGroup(), pilot.getUniqueId(),
                    PermissionType.getPermission(Permissions.BASTION_PLACE))) {
                continue;
            }

            // Optionally skip immature bastions
            if (this.plugin.getConfigManager().isRequireMaturity()) {
                long age = System.currentTimeMillis() - bastion.getPlaced();
                if (age < bastion.getType().getWarmupTime()) continue;
            }

            String typeName = bastion.getType().getName();
            if (typeName.equals(this.plugin.getConfigManager().getClaimsBastionName())) {
                return HappyGhastManager.GhastBastionTier.CLAIMS; // Strictest — short-circuit
            } else if (typeName.equals(this.plugin.getConfigManager().getCityBastionName())) {
                result = HappyGhastManager.GhastBastionTier.CITY;
            }
            // Any other type (e.g., babbysfirstbastion) → no effect, leave result as-is
        }
        return result;
    }

    /**
     * Whether the location is inside a claims bastion the given player cannot place in.
     */
    public boolean isHostileClaims(Player player, Location loc) {
        String claimsName = this.plugin.getConfigManager().getClaimsBastionName();
        return Bastion.getBastionManager().getBlockingBastions(loc).stream()
                .anyMatch(b -> !b.canPlace(player) && b.getType().getName().equals(claimsName));
    }
}
