package vg.civcraft.mc.civmodcore.world.locations.chunkmeta.block.fallback;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import vg.civcraft.mc.civmodcore.world.locations.chunkmeta.XZWCoord;
import vg.civcraft.mc.civmodcore.world.locations.chunkmeta.block.BlockBasedChunkMeta;
import vg.civcraft.mc.civmodcore.world.locations.chunkmeta.block.BlockDataObject;

public class SingleBlockTracker<D extends BlockDataObject<D>> {

    private final Map<XZWCoord, Map<Location, D>> blocks;

    public SingleBlockTracker() {
        blocks = new HashMap<>();
    }

    public synchronized void putBlock(D data, short worldID) {
        Map<Location, D> existing = blocks.computeIfAbsent(toCoord(data.getLocation(), worldID), s -> new HashMap<>());
        existing.put(data.getLocation(), data);
    }

    /**
     * Tracks the given data unless data is already tracked at its location.
     *
     * @return The instance tracked at the location afterwards: the given data, or the one already there
     */
    public synchronized D putIfAbsent(D data, short worldID) {
        Map<Location, D> existing = blocks.computeIfAbsent(toCoord(data.getLocation(), worldID), s -> new HashMap<>());
        D present = existing.putIfAbsent(data.getLocation(), data);
        return present != null ? present : data;
    }

    /**
     * Stops tracking the given data, but only if it is still the instance tracked at its location.
     *
     * @return Whether the data was removed
     */
    public synchronized boolean removeIfSame(D data, short worldID) {
        XZWCoord coord = toCoord(data.getLocation(), worldID);
        Map<Location, D> existing = blocks.get(coord);
        if (existing == null || existing.get(data.getLocation()) != data) {
            return false;
        }
        existing.remove(data.getLocation());
        if (existing.isEmpty()) {
            blocks.remove(coord);
        }
        return true;
    }

    public synchronized D getBlock(Location location, short worldID) {
        Map<Location, D> existing = blocks.get(toCoord(location, worldID));
        if (existing == null) {
            return null;
        }
        return existing.get(location);
    }

    public synchronized D removeBlock(Location location, short worldID) {
        Map<Location, D> existing = blocks.get(toCoord(location, worldID));
        if (existing == null) {
            return null;
        }
        return existing.remove(location);
    }

    public synchronized Collection<D> getAllForChunkAndRemove(XZWCoord chunk) {
        Map<Location, D> removed = blocks.remove(chunk);
        if (removed == null) {
            return Collections.emptyList();
        }
        return new ArrayList<>(removed.values());
    }

    private static XZWCoord toCoord(Location location, short worldID) {
        return new XZWCoord(BlockBasedChunkMeta.toChunkCoord(location.getBlockX()),
            BlockBasedChunkMeta.toChunkCoord(location.getBlockZ()), worldID);
    }

    public synchronized Collection<D> getAll() {
        List<D> result = new ArrayList<>();
        for (Map<Location, D> chunkMap : blocks.values()) {
            result.addAll(chunkMap.values());
        }
        return result;
    }

}
