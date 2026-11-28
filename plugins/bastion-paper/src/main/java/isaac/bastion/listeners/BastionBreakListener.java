package isaac.bastion.listeners;

import isaac.bastion.Bastion;
import isaac.bastion.BastionBlock;
import isaac.bastion.BastionType;
import isaac.bastion.manager.BastionBlockManager;
import isaac.bastion.storage.BastionBlockStorage;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.PistonMoveReaction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import vg.civcraft.mc.citadel.events.ReinforcementAcidBlockedEvent;
import vg.civcraft.mc.civmodcore.ui.CivUI;

public class BastionBreakListener implements Listener {

    private BastionBlockStorage storage;
    private BastionBlockManager manager;

    public BastionBreakListener(BastionBlockStorage storage, BastionBlockManager manager) {
        this.storage = storage;
        this.manager = manager;
    }

    private void dropBastionItem(Location loc, BastionType type, Player player, Component chatMessage) {
        BastionBlock live = storage.getBastionBlock(loc);
        if (live != null) {
            storage.deleteBastion(live);
        }
        ItemStack item = type.getItemRepresentation();
        new BukkitRunnable() {
            @Override
            public void run() {
                loc.getWorld().dropItem(loc.add(0.5, 0.5, 0.5), item).setVelocity(new Vector(0, 0.05, 0));

                if (player != null && chatMessage != null) {
                    CivUI.success(player, chatMessage);
                }
            }
        }.runTaskLater(Bastion.getPlugin(), 1);
        storage.deleteDeadBastion(loc); // just in case.
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAcidBlocked(ReinforcementAcidBlockedEvent event) {
        // Don't cancel: Citadel still needs to consume the acid and remove the reinforcement.
        // The block is already air by then, so its breakNaturally() drops nothing extra.
        Block block = event.getReinforcement().getLocation().getBlock();
        BastionType type = storage.getTypeAtLocation(block.getLocation());
        if (type == null) {
            type = storage.getAndRemovePendingBastion(block.getLocation());
        }
        if (type != null) {
            Bastion.getPlugin().getLogger().log(Level.INFO, "BastionType broken {0}", type.toString());

            BastionBlock bastion = storage.getBastionBlock(block.getLocation());
            if (bastion != null) {
                bastion.destroy();
            }
            block.setType(Material.AIR);
            dropBastionItem(block.getLocation(), type, null, null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        // we will only reach this is allowed by Citadel -- e.g. is not cancelled.
        Block block = event.getBlock();
        BastionType type = storage.getTypeAtLocation(block.getLocation());
        if (type == null) {
            type = storage.getAndRemovePendingBastion(block.getLocation());
        }
        if (type != null) {
            Bastion.getPlugin().getLogger().log(Level.INFO, "BastionType broken {0}", type.toString());

            Component chatMessage = null;
            BastionBlock bastion = storage.getBastionBlock(block.getLocation());
            if (bastion != null) {
                if (this.manager.canListBastionsForGroup(event.getPlayer(), bastion.getListGroupId())) {
                    chatMessage = this.manager.bastionDeletedMessage(bastion);
                }

                bastion.destroy();
            }
            event.setCancelled(true);
            block.setType(Material.AIR);
            dropBastionItem(block.getLocation(), type, event.getPlayer(), chatMessage);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        Iterator<Block> iterator = event.blockList().iterator();
        HashSet<Block> blocks = new HashSet<>();
        while (iterator.hasNext()) {
            Block block = iterator.next();
            BastionType type = storage.getTypeAtLocation(block.getLocation());
            if (type == null) {
                type = storage.getAndRemovePendingBastion(block.getLocation());
            }
            if (type != null) {
                if (blocks.contains(block)) {
                    continue;
                }
                blocks.add(block);
                block.setType(Material.AIR);
                dropBastionItem(block.getLocation(), type, null, null);
                iterator.remove(); // don't explode it, we've got it covered now.
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        Iterator<Block> iterator = event.blockList().iterator();
        HashSet<Block> blocks = new HashSet<>();
        while (iterator.hasNext()) {
            Block block = iterator.next();
            BastionType type = storage.getTypeAtLocation(block.getLocation());
            if (type == null) {
                type = storage.getAndRemovePendingBastion(block.getLocation());
            }
            if (type != null) {
                if (blocks.contains(block)) {
                    continue;
                }
                blocks.add(block);
                block.setType(Material.AIR);
                dropBastionItem(block.getLocation(), type, null, null);
                iterator.remove(); // don't explode it, we've got it covered now.
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        // we will only reach this if citadel allows
        handlePistonMove(event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (!event.isSticky()) return;
        handlePistonMove(event.getBlocks(), event.getDirection());
    }

    private void handlePistonMove(List<Block> moved, BlockFace direction) {
        // Pull every pending entry out first, then re-add at the destinations, so a
        // bastion moving into a spot another moving bastion is vacating isn't clobbered.
        Map<Location, BastionType> pendingMoves = new HashMap<>();
        for (Block block : moved) {
            Location from = block.getLocation();
            BastionType pending = storage.getAndRemovePendingBastion(from);
            BastionType type = pending != null ? pending : storage.getTypeAtLocation(from);
            if (type == null) {
                continue;
            }
            if (block.getPistonMoveReaction() == PistonMoveReaction.BREAK) {
                dropBastionItem(from, type, null, null);
                block.setType(Material.AIR);
            } else if (block.getPistonMoveReaction() == PistonMoveReaction.MOVE) {
                Location to = block.getRelative(direction).getLocation();
                if (pending != null) {
                    pendingMoves.put(to, pending);
                } else {
                    storage.moveDeadBastion(from, to);
                }
            }
        }
        pendingMoves.forEach(storage::addPendingBastion);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        Block block = event.getBlock();
        BastionType type = storage.getTypeAtLocation(block.getLocation());
        if (type == null) {
            type = storage.getAndRemovePendingBastion(block.getLocation());
        }
        if (type != null) {
            block.setType(Material.AIR);
            dropBastionItem(block.getLocation(), type, null, null);
            event.setCancelled(true);
        }
    }
}
