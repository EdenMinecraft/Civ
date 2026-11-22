package com.untamedears.realisticbiomes.growth;

import com.untamedears.realisticbiomes.PlantManager;
import com.untamedears.realisticbiomes.RealisticBiomes;
import com.untamedears.realisticbiomes.model.Plant;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.bukkit.Material;
import org.bukkit.TreeType;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Sapling;

public class TreeGrower extends AgeableGrower {

    static final long FAILED_GROWTH_RETRY_DELAY = TimeUnit.MINUTES.toMillis(5);

    private static final TreeType[] POPLAR_TREES = {TreeType.RED_POPLAR, TreeType.ORANGE_POPLAR, TreeType.YELLOW_POPLAR};

    private static boolean adjacentSaplingCheck(Material mat, Block northwest) {
        for (Block block : new Block[]{northwest, northwest.getRelative(1, 0, 0), northwest.getRelative(0, 0, 1),
            northwest.getRelative(1, 0, 1)}) {
            if (block == null) {
                return false;
            }
            if (block.getType() != mat) {
                return false;
            }
        }
        return true;
    }

    private static boolean canBeBig(Material mat) {
        switch (mat) {
            case OAK_SAPLING:
            case BIRCH_SAPLING:
            case ACACIA_SAPLING:
            case CHORUS_FLOWER:
            case FLOWERING_AZALEA:
            case CHERRY_SAPLING:
            case MANGROVE_PROPAGULE:
            case POPLAR_SAPLING:
                return false;
            case DARK_OAK_SAPLING:
            case JUNGLE_SAPLING:
            case SPRUCE_SAPLING:
            case PALE_OAK_SAPLING:
                return true;
            default:
                return false;
        }
    }

    /**
     * Checks whether the block is part of a valid 2x2 grid
     *
     * @param block Block to check for
     * @param mat   Sapling material
     * @return True if the block is part of a 2x2 sapling grid and could grow large,
     * false otherwise
     */
    private static boolean canGrowBig(Block block, Material mat) {
        return adjacentSaplingCheck(mat, block.getRelative(-1, 0, -1))
            || adjacentSaplingCheck(mat, block.getRelative(0, 0, -1))
            || adjacentSaplingCheck(mat, block.getRelative(-1, 0, 0)) || adjacentSaplingCheck(mat, block);
    }

    /**
     * Checks whether the block is part of a 2x2 grid and returns the north west block
     *
     * @param block to check for
     * @param mat   Sapling material
     * @return North west block; null if the block is not part of a 2x2 sapling grid
     */
    private static Block findNWSapling(Block block, Material mat) {
        Block northwest = null;
        for (Block nwCandidate : new Block[]{block.getRelative(-1, 0, -1), block.getRelative(0, 0, -1),
            block.getRelative(-1, 0, 0), block}) {
            if (adjacentSaplingCheck(mat, nwCandidate)) {
                northwest = nwCandidate;
                break;
            }
        }
        if (northwest == null) {
            return null;
        }
        return northwest;
    }

    private static void removeSapling(Block block) {
        PlantManager manager = RealisticBiomes.getInstance().getPlantManager();
        Plant plant = manager.getPlant(block);
        if (plant != null) {
            manager.deletePlant(plant);
        }
        block.setType(Material.AIR);
    }

    private static void deletePlantAt(Block block) {
        PlantManager manager = RealisticBiomes.getInstance().getPlantManager();
        Plant plant = manager.getPlant(block);
        if (plant != null) {
            manager.deletePlant(plant);
        }
    }

    private static void deleteBigTreePlants(Block northwest) {
        Block northeast = northwest.getRelative(BlockFace.EAST);
        Block southwest = northwest.getRelative(BlockFace.SOUTH);
        Block southeast = northeast.getRelative(BlockFace.SOUTH);

        deletePlantAt(northwest);
        deletePlantAt(northeast);
        deletePlantAt(southwest);
        deletePlantAt(southeast);
    }

    /**
     * Remove a 2x2 saplings grid given its north west block
     *
     * @param northwest the north west block of the 2x2 grid
     * @param mat       Sapling material
     */
    private static void clearBigTreeSaplings(Block northwest, Material mat) {
        Block northeast = northwest.getRelative(BlockFace.EAST);
        Block southwest = northwest.getRelative(BlockFace.SOUTH);
        Block southeast = northeast.getRelative(BlockFace.SOUTH);

        northwest.setType(Material.AIR);
        northeast.setType(Material.AIR);
        southwest.setType(Material.AIR);
        southeast.setType(Material.AIR);
    }

    private static TreeType remapSaplingToTree(Material mat, boolean big) {
        switch (mat) {
            case OAK_SAPLING:
                return TreeType.TREE;
            case BIRCH_SAPLING:
                return TreeType.BIRCH;
            case ACACIA_SAPLING:
                return TreeType.ACACIA;
            case FLOWERING_AZALEA:
                return TreeType.AZALEA;
            case CHERRY_SAPLING:
                return TreeType.CHERRY;
            case POPLAR_SAPLING:
                return POPLAR_TREES[ThreadLocalRandom.current().nextInt(POPLAR_TREES.length)];
            case MANGROVE_PROPAGULE:
                return big ? TreeType.TALL_MANGROVE : TreeType.MANGROVE;
            case DARK_OAK_SAPLING:
                return big ? TreeType.DARK_OAK : null;
            case PALE_OAK_SAPLING:
                return big ? TreeType.PALE_OAK : null;
            case JUNGLE_SAPLING:
                return big ? TreeType.JUNGLE : TreeType.SMALL_JUNGLE;
            case SPRUCE_SAPLING:
                return big ? TreeType.MEGA_REDWOOD : TreeType.REDWOOD;
            case CHORUS_FLOWER:
                return TreeType.CHORUS_PLANT;
            default:
                return null;
        }
    }


    public TreeGrower(Material saplingType) {
        super(saplingType, 1, 1);
    }

    @Override
    public int getStage(Plant plant) {
        Block block = plant.getLocation().getBlock();
        if (block.getType() != this.material) {
            return -1;
        }
        return 0;
    }

    @Override
    public boolean setStage(Plant plant, int stage) {
        if (stage < 1) {
            return true;
        }
        Block block = plant.getLocation().getBlock();
        // Re-Read the block data to make sure it is up to date
        if (!(block.getBlockData() instanceof Sapling)) {
            return true;
        }
        Material mat = block.getType();
        boolean canBeBig = canBeBig(mat);
        Block northwest = null;
        if (canBeBig) {
            canBeBig = canGrowBig(block, mat);
            if (canBeBig) {
                northwest = findNWSapling(block, mat);
            }
        }
        TreeType type = remapSaplingToTree(mat, canBeBig);
        if (type == null) {
            return true;
        }
        if (canBeBig && northwest != null) {
            clearBigTreeSaplings(northwest, mat);
            if (!northwest.getLocation().getWorld().generateTree(northwest.getLocation(), type)) {
                // failed, so restore all 4 saplings
                Block northeast = northwest.getRelative(BlockFace.EAST);
                Block southwest = northwest.getRelative(BlockFace.SOUTH);
                Block southeast = northeast.getRelative(BlockFace.SOUTH);
                northwest.setType(mat);
                northeast.setType(mat);
                southwest.setType(mat);
                southeast.setType(mat);
            } else {
                // succeeded, so delete the plant records
                deleteBigTreePlants(northwest);
            }
        } else {
            block.setType(Material.AIR);
            if (!block.getLocation().getWorld().generateTree(block.getLocation(), type)) {
                // failed, so restore sapling
                block.setType(mat);
            }
        }
        return true;
    }

    @Override
    public boolean deleteOnFullGrowth() {
        return true;
    }

    @Override
    public long getGrowthFailureRetryDelay() {
        // trees fail to generate when obstructed, which players can clear up
        return FAILED_GROWTH_RETRY_DELAY;
    }

}
