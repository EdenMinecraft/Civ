package isaac.bastion.listeners;

import isaac.bastion.Bastion;
import isaac.bastion.BastionBlock;
import isaac.bastion.BastionType;
import isaac.bastion.Permissions;
import isaac.bastion.commands.PlayersStates;
import isaac.bastion.commands.PlayersStates.Mode;
import isaac.bastion.manager.BastionBlockManager;
import isaac.bastion.storage.BastionBlockStorage;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;
import vg.civcraft.mc.citadel.Citadel;
import vg.civcraft.mc.citadel.events.ReinforcementCreationEvent;
import vg.civcraft.mc.citadel.model.Reinforcement;
import vg.civcraft.mc.civmodcore.ui.CivUI;
import vg.civcraft.mc.namelayer.NameLayerAPI;
import vg.civcraft.mc.namelayer.permission.PermissionType;

public class BastionInteractListener implements Listener {

    private BastionBlockManager blockManager;
    private BastionBlockStorage blockStorage;

    public BastionInteractListener() {
        blockManager = Bastion.getBastionManager();
        blockStorage = Bastion.getBastionStorage();
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockClicked(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.RIGHT_CLICK_AIR) {
            return;
        }

        final Player player = event.getPlayer();

        //Stop boat places in bastions
        Material isBoat = player.getInventory().getItemInMainHand().getType();
        Material offhand = player.getInventory().getItemInOffHand().getType();
        if (Tag.ITEMS_BOATS.isTagged(isBoat) || Tag.ITEMS_BOATS.isTagged(offhand) && event.getClickedBlock() != null) {
            Set<Block> blocks = new CopyOnWriteArraySet<>();
            blocks.add(event.getClickedBlock());
            Set<BastionBlock> blocking = blockManager.getBlockingBastionsWithoutPermission(event.getClickedBlock().getLocation(),
                event.getPlayer().getUniqueId(), PermissionType.getPermission(Permissions.BASTION_PLACE));
            for (BastionBlock b : blocking) {
                if (!b.getType().isOnlyDirectDestruction()) {
                    event.setCancelled(true);
                    CivUI.error(player, "That boat is blocked by a bastion");
                    return;
                }
            }
        }

        if (PlayersStates.playerInMode(player, Mode.NORMAL)) {
            return;
        }

        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) {
            return;
        }

        Block block = event.getClickedBlock();

        if (PlayersStates.playerInMode(player, Mode.INFO)) {
            boolean dev = player.hasPermission("Bastion.dev");
            Component info = blockManager.infoMessage(dev, block.getRelative(event.getBlockFace()), block, player);

            CivUI.info(player, info);
        } else if (PlayersStates.playerInMode(player, Mode.DELETE)) {
            BastionBlock bastionBlock = blockStorage.getBastionBlock(block.getLocation());

            if (bastionBlock == null) {
                return;
            }

            if (bastionBlock.canRemove(player)) {
                Component message = blockManager.bastionDeletedMessage(bastionBlock);
                bastionBlock.destroy();
                CivUI.success(player, message);
                event.setCancelled(true);
            }
        } else if (PlayersStates.playerInMode(player, Mode.MATURE)) {
            BastionBlock bastionBlock = blockStorage.getBastionBlock(block.getLocation());

            if (bastionBlock == null) {
                return;
            }
            bastionBlock.mature();
            CivUI.success(player, "Matured");
        } else if (PlayersStates.playerInMode(player, Mode.BASTION)) {
            final BastionType type = blockStorage.getPendingBastion(block.getLocation());
            if (type == null) return; //if it wasnt stored it cant have been a bastion
            Reinforcement reinforcement = Citadel.getInstance().getReinforcementManager().getReinforcement(block.getLocation());
            if (reinforcement == null) {
                CivUI.error(player, "Reinforce the bastion block first");
                return;
            }

            if (NameLayerAPI.getGroupManager().hasAccess(reinforcement.getGroup(), player.getUniqueId(), PermissionType.getPermission(Permissions.BASTION_PLACE))) {
                final Location loc = block.getLocation().clone();
                new BukkitRunnable() {
                    @Override
                    public void run() {
                        // Re-check: the block may have been broken since the click.
                        if (blockStorage.getPendingBastion(loc) != type) return;
                        if (blockStorage.createBastion(loc, type, player)) {
                            blockStorage.getAndRemovePendingBastion(loc);
                            CivUI.success(player, blockManager.bastionCreatedMessage(loc, reinforcement));
                        } else {
                            CivUI.error(player, "Failed to create the bastion");
                        }
                    }
                }.runTask(Bastion.getPlugin());
            } else {
                CivUI.error(player, "You don't have the right permission");
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        ItemStack inHand = event.getItemInHand();
        if (inHand == null) {
            return;
        }

        BastionType type = blockToType(event.getBlock(), inHand);
        if (type != null) {
            Bastion.getPlugin().getLogger().log(Level.INFO, "Pending a bastion at {0}", event.getBlock().getLocation());
            blockStorage.addPendingBastion(event.getBlock().getLocation(), type);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockPlaceMonitor(BlockPlaceEvent event) {
        if (!event.isCancelled()) {
            return;
        }
        ItemStack inHand = event.getItemInHand();

        BastionType type = blockToType(event.getBlock(), inHand);
        if (type != null) {
            blockStorage.getAndRemovePendingBastion(event.getBlock().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onReinforcement(ReinforcementCreationEvent event) {
        Block block = event.getReinforcement().getLocation().getBlock();

        // Only remove the pending entry once the bastion actually exists, otherwise
        // the block would revert to a plain item when broken.
        final BastionType type = blockStorage.getPendingBastion(block.getLocation());
        if (type != null && PlayersStates.playerInMode(event.getPlayer(), Mode.OFF)) {
            // /bsf: reinforce without activating. Leave it pending so it still drops
            // as a bastion and can be activated later with /bsb.
            return;
        }
        if (type != null) {
            // Check Permissions.BASTION_PLACE; Citadel handles the canBypass() check...
            Reinforcement reinforcement = event.getReinforcement();
            final Player player = event.getPlayer();
            if (!NameLayerAPI.getGroupManager().hasAccess(reinforcement.getGroup(), player.getUniqueId(), PermissionType.getPermission(Permissions.BASTION_PLACE))) {
                event.setCancelled(true);
                CivUI.error(event.getPlayer(), "You lack permission to create a bastion on this group");
                return;
            }
            // end Check Permissions.BASTION_PLACE

            Bastion.getPlugin().getLogger().log(Level.INFO, "Registering to create a {0} bastion", type);
            final Location loc = block.getLocation().clone();
            // Can't do it immediately, as the reinforcement doesn't exist _during_ the create event.
            new BukkitRunnable() {
                @Override
                public void run() {
                    // Re-check: the block may have been broken since the event.
                    if (blockStorage.getPendingBastion(loc) != type) return;
                    if (blockStorage.createBastion(loc, type, player)) {
                        blockStorage.getAndRemovePendingBastion(loc);
                        CivUI.success(player, blockManager.bastionCreatedMessage(loc, reinforcement));
                    } else {
                        CivUI.error(player, "Failed to create the bastion");
                    }
                }
            }.runTask(Bastion.getPlugin());
        } else {
            if (blockManager.changeBastionGroup(event.getPlayer(), event.getReinforcement(), block.getLocation()) == Boolean.FALSE) {
                event.setCancelled(true);
                CivUI.error(event.getPlayer(), "You lack permission to alter a bastion with this group");
            }
        }
    }

    public BastionType blockToType(Block block, ItemStack inHand) {
        Material mat = block.getType(); //, block.getData()); -- again, we can't differentiate based on this?
        String displayName = null;
        List<String> lore = null;
        if (inHand != null) {
            ItemMeta im = inHand.getItemMeta();
            if (im != null && im.hasLore()) {
                lore = im.getLore();
            }
            if (im != null && im.hasDisplayName()) {
                displayName = im.getDisplayName();
            }
        }
        BastionType type = BastionType.getBastionType(mat, displayName, lore);
        return type;
    }
}
