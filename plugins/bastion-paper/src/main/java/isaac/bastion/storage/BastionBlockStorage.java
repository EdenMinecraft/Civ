package isaac.bastion.storage;

import com.github.davidmoten.rtree2.Entry;
import com.github.davidmoten.rtree2.RTree;
import com.github.davidmoten.rtree2.geometry.Rectangle;
import com.github.davidmoten.rtree2.geometry.internal.PointDouble;
import isaac.bastion.Bastion;
import isaac.bastion.BastionBlock;
import isaac.bastion.BastionType;
import isaac.bastion.event.BastionCreateEvent;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import vg.civcraft.mc.citadel.model.Reinforcement;
import vg.civcraft.mc.civmodcore.dao.ManagedDatasource;
import vg.civcraft.mc.civmodcore.world.locations.QTBox;

public class BastionBlockStorage {

    private ManagedDatasource db;
    private Logger log;

    private Map<World, RTree<BastionBlock, Rectangle>> blocks;
    private Set<BastionBlock> changed;
    private Set<BastionBlock> bastions;
    private Map<Integer, List<BastionBlock>> groups;
    private Map<Location, String> dead;
    private int taskId;

    /**
     * Chunk PDC key holding pending bastions in that chunk: a nested container
     * mapping "x_y_z" to the bastion type name.
     */
    private final NamespacedKey pendingKey = new NamespacedKey(Bastion.getPlugin(), "pending_bastions");

    private static final String addBastion = "insert into bastion_blocks (bastion_type, loc_x, loc_y, loc_z, loc_world, placed) values (?,?,?,?,?,?);";
    private static final String updateBastion = "update bastion_blocks set placed=? where bastion_id=?;";
    private static final String deleteBastion = "delete from bastion_blocks where bastion_id=?;";
    private static final String setDead = "update bastion_blocks set dead=1 where bastion_id=?;";
    private static final String deleteDead = "delete from bastion_blocks where loc_world=? and loc_x=? and loc_y=? and loc_z=?;";
    private static final String moveDead = "update bastion_blocks set loc_world=?, loc_x=?, loc_y=?, loc_z=? where loc_world=? and loc_x=? and loc_y=? and loc_z=?;";

    public BastionBlockStorage(ManagedDatasource db, Logger log) {
        blocks = new HashMap<>();
        changed = new TreeSet<>();
        bastions = new TreeSet<>();
        groups = new HashMap<>();
        dead = new HashMap<>();
        this.db = db;
        this.log = log;
        long saveDelay = 86400000 / Bastion.getPlugin().getConfig().getLong("mysql.savesPerDay", 64);
        taskId = new BukkitRunnable() {
            @Override
            public void run() {
                update();
            }
        }.runTaskTimer(Bastion.getPlugin(), saveDelay, saveDelay).getTaskId();
    }

    /**
     * Updates all remaining bastions and cancels the update task
     */
    public void close() {
        Bukkit.getScheduler().cancelTask(taskId);
        update();
    }

    /**
     * Creates a new bastion and adds it to the database
     *
     * @param loc  The location of the bastion
     * @param type The type of bastion
     * @return Whether or not the bastion was created successfully
     */
    public boolean createBastion(Location loc, BastionType type, Player owner) {
        long placed = System.currentTimeMillis();
        BastionBlock bastion = new BastionBlock(loc, placed, -1, type);
        BastionCreateEvent event = new BastionCreateEvent(bastion, owner);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return false;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(addBastion, Statement.RETURN_GENERATED_KEYS);) {
            ps.setString(1, type.getName());
            ps.setInt(2, loc.getBlockX());
            ps.setInt(3, loc.getBlockY());
            ps.setInt(4, loc.getBlockZ());
            ps.setString(5, loc.getWorld().getName());
            ps.setLong(6, placed);
            ps.executeUpdate();
            int id = -1;
            try (ResultSet nid = ps.getGeneratedKeys();) {
                if (nid.next()) {
                    id = nid.getInt(1);
                }
            }
            if (id < 0) {
                log.log(Level.WARNING, "Failed to get ID of bastion during insert at {0}, rolling back", loc);
                dead.put(loc, bastion.getType().getName());
                deleteDeadBastion(loc);
                return false;
            }
            bastion.setId(id);
            addBastion(bastion);
        } catch (SQLException e) {
            log.log(Level.WARNING, "Problem saving bastion at " + bastion.getLocation().toString(), e);
            return false;
        }
        return true;
    }

    /**
     * Deletes a bastion from the database
     *
     * @param bastion The bastion to delete
     */
    public void deleteBastion(BastionBlock bastion) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(deleteBastion)) {
            ps.setInt(1, bastion.getId());
            ps.executeUpdate();
            try {
                removeBastion(bastion);
            } catch (NullPointerException npe) {
                log.log(Level.WARNING, "Bastion wasn't in cache, or failed to remove from cache: " + bastion.getLocation().toString(), npe);
            }
        } catch (SQLException e) {
            log.log(Level.WARNING, "Failed to delete a bastion at " + bastion.getLocation().toString(), e);
        }
    }

    /**
     * Sets a bastion as dead but still in the world
     *
     * @param bastion The bastion that died
     */
    public void setBastionAsDead(BastionBlock bastion) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(setDead)) {
            ps.setInt(1, bastion.getId());
            ps.executeUpdate();
            removeBastion(bastion);
            dead.put(bastion.getLocation(), bastion.getType().getName());
        } catch (SQLException e) {
            log.log(Level.WARNING, "Failed to set bastion as dead at " + bastion.getLocation().toString(), e);
        }
    }

    public void deleteDeadBastion(Location loc) {
        if (!dead.containsKey(loc)) return;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(deleteDead)) {
            ps.setString(1, loc.getWorld().getName());
            ps.setInt(2, loc.getBlockX());
            ps.setInt(3, loc.getBlockY());
            ps.setInt(4, loc.getBlockZ());
            ps.executeUpdate();
            dead.remove(loc);
        } catch (SQLException e) {
            log.log(Level.WARNING, "Failed to delete dead bastion at " + loc.toString(), e);
        }
    }

    public void moveDeadBastion(Location from, Location to) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(moveDead)) {
            ps.setString(1, to.getWorld().getName());
            ps.setInt(2, to.getBlockX());
            ps.setInt(3, to.getBlockY());
            ps.setInt(4, to.getBlockZ());
            ps.setString(5, from.getWorld().getName());
            ps.setInt(6, from.getBlockX());
            ps.setInt(7, from.getBlockY());
            ps.setInt(8, from.getBlockZ());
            ps.executeUpdate();
            dead.put(to, dead.remove(from));
        } catch (SQLException e) {
            log.log(Level.WARNING, "Failed to move bastion at " + from.toString() + " to " + to.toString(), e);
        }
    }

    /**
     * Updates a bastion in the database
     *
     * @param bastion The bastion to update
     */
    private void updateBastion(BastionBlock bastion) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(updateBastion)) {
            ps.setLong(1, bastion.getPlaced());
            ps.setInt(2, bastion.getId());
            ps.executeUpdate();
        } catch (SQLException e) {
            log.log(Level.WARNING, "Failed to update bastion at " + bastion.getLocation().toString(), e);
        }
    }

    /**
     * Adds this bastion to a set of bastions to be updated
     *
     * @param bastion The bastion to be updated
     */
    public void updated(BastionBlock bastion) {
        changed.add(bastion);
    }

    /**
     * Find bastions that intersect a location
     *
     * @param loc The location to check
     * @return A set of QTBoxes (bastions) that overlap with the location
     */
    public Set<BastionBlock> forLocation(Location loc) {
        Iterable<Entry<BastionBlock, Rectangle>> search = blocks.get(loc.getWorld()).search(PointDouble.create(loc.getBlockX(), loc.getBlockZ()));
        Set<BastionBlock> result = new HashSet<>();
        for (Entry<BastionBlock, Rectangle> qt : search) {
            if (qt.value().inField(loc)) {
                result.add(qt.value());
            }
        }
        return result;
    }

    /**
     * Retrieve possible blocking bastions for a thrown pearl
     *
     * @param loc         The location of the pearl
     * @param maxDistance The max distance the pearl could be from a bastion without collision
     * @return A set of bastions a pearl could collide with
     */
    public Set<BastionBlock> getPossibleTeleportBlocking(Location loc, double maxDistance) {
        Iterable<Entry<BastionBlock, Rectangle>> search = blocks.get(loc.getWorld()).search(PointDouble.create(loc.getBlockX(), loc.getBlockZ()), maxDistance);

        double maxDistanceSquared = maxDistance * maxDistance;
        double maxBoxDistanceSquared = maxDistanceSquared * 2.0;

        Set<BastionBlock> result = new TreeSet<>();

        for (Entry<BastionBlock, Rectangle> entry : search) {
            BastionBlock bastion = entry.value();
            BastionType type = bastion.getType();
            // Skip bastions who don't do midair blocking.
            if (!type.isBlockPearls() || !type.isBlockMidair()) continue;
            // Check on other conditions.
            if (((type.isSquare() && bastion.getLocation().distanceSquared(loc) <= maxBoxDistanceSquared) ||
                (!type.isSquare() && bastion.getLocation().distanceSquared(loc) <= maxDistanceSquared)) &&
                (!type.isRequireMaturity() || bastion.isMature())) {
                result.add(bastion);
            }
        }
        return result;
    }

    /**
     * Retrieve possible blocking bastions for elytra flight
     *
     * @param maxDistance The max distance you could be without collision
     * @param locs        The locations the player is at while flying
     * @return A set of bastions a flying player could collide with
     */
    public Set<BastionBlock> getPossibleFlightBlocking(double maxDistance, Location... locs) {
        Set<BastionBlock> result = new TreeSet<>();
        double maxDistanceSquared = maxDistance * maxDistance;
        double maxBoxDistanceSquared = maxDistanceSquared * 2.0;

        for (Location loc : locs) {
            Iterable<Entry<BastionBlock, Rectangle>> search = blocks.get(loc.getWorld()).search(PointDouble.create(loc.getBlockX(), loc.getBlockZ()), maxDistance);
            Location yLoc = loc.clone();

            for (Entry<BastionBlock, Rectangle> entry : search) {
                BastionBlock bastion = entry.value();
                BastionType type = bastion.getType();
                // Don't add bastions that don't block flight
                if (!type.isBlockElytra()) continue;
                yLoc.setY(bastion.getLocation().getY());
                // Fixed for square field nearness, using diagonal distance as max -- (radius * sqrt(2)) ^ 2
                if (((type.isSquare() && bastion.getLocation().distanceSquared(yLoc) <= maxBoxDistanceSquared) ||
                    (!type.isSquare() && bastion.getLocation().distanceSquared(yLoc) <= maxDistanceSquared)) &&
                    (!type.isElytraRequireMature() || bastion.isMature())) {
                    result.add(bastion);
                }
            }
        }
        return result;
    }

    /**
     * Retrieves a bastion at a given location
     *
     * @param loc Location of the bastion block
     * @return The bastion block, can be null
     */
    public BastionBlock getBastionBlock(Location loc) {
        Set<? extends QTBox> possible = forLocation(loc);
        for (QTBox box : possible) {
            BastionBlock bastion = (BastionBlock) box;
            if (bastion.getLocation().equals(loc)) {
                return bastion;
            }
        }
        return null;
    }

    /**
     * Gets the type of the bastion, dead or alive, at a location
     *
     * @param loc Location of the bastion
     * @return The type of bastion, can be null
     */
    public BastionType getTypeAtLocation(Location loc) {
        BastionBlock bastion = getBastionBlock(loc);
        if (bastion != null) {
            return bastion.getType();
        }
        String type = dead.get(loc);
        if (type != null) {
            return BastionType.getBastionType(type);
        }
        return null;
    }

    /**
     * Loads all bastions from the database
     */
    //@SuppressWarnings("deprecation")
    public void loadBastions() {
        for (World world : Bukkit.getWorlds()) {
            blocks.put(world, RTree.star().create());
            try (Connection conn = db.getConnection();
                 PreparedStatement ps = conn.prepareStatement("select * from bastion_blocks where loc_world=?;")) {
                ps.setString(1, world.getName());
                ResultSet result = ps.executeQuery();
                while (result.next()) {
                    int x = result.getInt("loc_x");
                    int y = result.getInt("loc_y");
                    int z = result.getInt("loc_z");
                    int id = result.getInt("bastion_id");
                    long placed = result.getLong("placed");
                    BastionType type = BastionType.getBastionType(result.getString("bastion_type"));
                    boolean died = result.getBoolean("dead");
                    Location loc = new Location(world, x, y, z);
                    BastionBlock block = new BastionBlock(loc, placed, id, type);
                    if (died) {
                        dead.put(loc, block.getType().getName());
                    } else {
                        addBastion(block);
                    }
                }
            } catch (SQLException e) {
                log.log(Level.SEVERE, "Error loading bastions from database, shutting down", e);
                Bukkit.getServer().getPluginManager().disablePlugin(Bastion.getPlugin());
            }
        }
    }

    private void update() {
        int count = changed.size();
        for (BastionBlock block : changed) {
            updateBastion(block);
        }
        changed.clear();
        log.info("Updated " + count + " bastions");
    }

    /**
     * List groups methods
     **/

    public void changeBastionGroup(BastionBlock bastion) {
        Reinforcement rein = bastion.getReinforcement();
        changeBastionGroup(bastion, rein != null ? rein.getGroupId() : null);
    }

    /**
     * Moves a bastion to a new group in the group index. Takes the group id
     * explicitly because Citadel fires ReinforcementGroupChangeEvent before
     * it calls setGroup, so the reinforcement still reports the old group.
     */
    public void changeBastionGroup(BastionBlock bastion, Integer newGroupId) {
        // Read outside the groups lock, same lock ordering as removeBastion.
        Integer oldGroupId = bastion.getListGroupId();
        synchronized (groups) {
            if (oldGroupId != null) {
                List<BastionBlock> oldGroupBastions = groups.get(oldGroupId);

                if (oldGroupBastions != null) {
                    oldGroupBastions.remove(bastion);
                }
            }

            bastion.setListGroupId(newGroupId);

            if (newGroupId != null) {
                groups.computeIfAbsent(newGroupId, k -> new ArrayList<>()).add(bastion);
            }
        }
    }

    public void getBastionsByGroupIds(List<Integer> groupIds, List<BastionBlock> result) {
        synchronized (groups) {
            for (Integer groupId : groupIds) {
                List<BastionBlock> groupBastions = groups.get(groupId);

                if (groupBastions != null) {
                    for (BastionBlock bastion : groupBastions) {
                        result.add(bastion);
                    }
                }
            }
        }
    }

    public void mergeGroups(int toGroupId, List<Integer> fromGroupIds) {
        synchronized (groups) {
            List<BastionBlock> toGroupBastions = null;

            for (int fromGroupId : fromGroupIds) {
                List<BastionBlock> fromGroupBastions = groups.get(fromGroupId);

                if (fromGroupBastions == null) continue;

                if (toGroupBastions == null) {
                    toGroupBastions = groups.get(toGroupId);

                    if (toGroupBastions == null) {
                        groups.put(toGroupId, toGroupBastions = new ArrayList<>());
                    }
                }

                toGroupBastions.addAll(fromGroupBastions);

                groups.remove(fromGroupId);
            }
        }
    }

    public void removeGroups(List<Integer> groupIds) {
        synchronized (groups) {
            for (int groupId : groupIds) {
                groups.remove(groupId);
            }
        }
    }

    public void indexBastionByGroup(BastionBlock bastion, int groupId) {
        synchronized (groups) {
            List<BastionBlock> groupBastions = groups.get(groupId);
            if (groupBastions == null) {
                groups.put(groupId, groupBastions = new ArrayList<>());
            }
            groupBastions.add(bastion);
        }
    }

    private void addBastion(BastionBlock bastion) {
        bastions.add(bastion);
        blocks.put(bastion.getLocation().getWorld(), blocks.get(bastion.getLocation().getWorld()).add(bastion, bastion.asRectangle()));

        Integer groupId = bastion.getListGroupId();
        if (groupId != null) {
            indexBastionByGroup(bastion, groupId);
        }
    }

    private void removeBastion(BastionBlock bastion) {
        // Read once outside the groups lock: the slow backfill in
        // getListGroupId takes the bastion's monitor, and entering it while
        // holding `groups` would reverse the lock order taken by addBastion.
        Integer groupId = bastion.getListGroupId();
        if (groupId != null) {
            synchronized (groups) {
                List<BastionBlock> groupBastions = groups.get(groupId);

                if (groupBastions != null) {
                    groupBastions.remove(bastion);
                }
            }
        }

        bastions.remove(bastion);
        blocks.put(bastion.getLocation().getWorld(), blocks.get(bastion.getLocation().getWorld()).delete(bastion, bastion.asRectangle()));
    }

    /**
     * Gets a set of all bastion blocks across all worlds
     *
     * @return All the bastion blocks
     */
    public Set<BastionBlock> getAllBastions() {
        return bastions;
    }

    /**
     * Gets all bastions of a certain type
     *
     * @param type The type of bastion you want
     * @return A set of bastions of that type
     */
    public Set<BastionBlock> getBastionsForType(BastionType type) {
        Set<BastionBlock> forType = new HashSet<BastionBlock>();
        for (BastionBlock bastion : bastions) {
            if (bastion.getType().equals(type)) {
                forType.add(bastion);
            }
        }
        return forType;
    }

    /*
     * Pending bastions are bastion blocks that have been placed but are not yet
     * live (unreinforced, or reinforced in /bsf mode). They live in the chunk's
     * PersistentDataContainer, so they are saved with the world and survive
     * restarts without a database row. All callers are block events, so the chunk
     * is already loaded.
     */

    /**
     * @param loc The location to check for a pending bastion
     * @return True if a bastion is pending there.
     */
    public boolean isPendingBastion(Location loc) {
        return getPendingBastion(loc) != null;
    }

    /**
     * Get the type of the pending bastion at a location without removing it.
     *
     * @param loc The location to look up
     * @return The type of the pending bastion, or null if there is none.
     */
    public BastionType getPendingBastion(Location loc) {
        PersistentDataContainer pending = loc.getChunk().getPersistentDataContainer()
            .get(pendingKey, PersistentDataType.TAG_CONTAINER);
        if (pending == null) {
            return null;
        }
        String typeName = pending.get(blockKey(loc), PersistentDataType.STRING);
        return typeName == null ? null : BastionType.getBastionType(typeName);
    }

    /**
     * Remove from pending and return the type removed.
     *
     * @param loc The location to remove a pending bastion from
     * @return The type of the bastion that was pending, or null if there was none.
     */
    public BastionType getAndRemovePendingBastion(Location loc) {
        PersistentDataContainer chunkPdc = loc.getChunk().getPersistentDataContainer();
        PersistentDataContainer pending = chunkPdc.get(pendingKey, PersistentDataType.TAG_CONTAINER);
        if (pending == null) {
            return null;
        }
        NamespacedKey key = blockKey(loc);
        String typeName = pending.get(key, PersistentDataType.STRING);
        if (typeName == null) {
            return null;
        }
        pending.remove(key);
        if (pending.isEmpty()) {
            chunkPdc.remove(pendingKey);
        } else {
            chunkPdc.set(pendingKey, PersistentDataType.TAG_CONTAINER, pending);
        }
        return BastionType.getBastionType(typeName);
    }

    /**
     * Record that a bastion block has been placed at a location but is not yet live.
     *
     * @param loc  The location of the pending bastion
     * @param type The type of the pending bastion
     */
    public void addPendingBastion(Location loc, BastionType type) {
        PersistentDataContainer chunkPdc = loc.getChunk().getPersistentDataContainer();
        PersistentDataContainer pending = chunkPdc.get(pendingKey, PersistentDataType.TAG_CONTAINER);
        if (pending == null) {
            pending = chunkPdc.getAdapterContext().newPersistentDataContainer();
        }
        pending.set(blockKey(loc), PersistentDataType.STRING, type.getName());
        chunkPdc.set(pendingKey, PersistentDataType.TAG_CONTAINER, pending);
    }

    private NamespacedKey blockKey(Location loc) {
        return new NamespacedKey(Bastion.getPlugin(), loc.getBlockX() + "_" + loc.getBlockY() + "_" + loc.getBlockZ());
    }
}
