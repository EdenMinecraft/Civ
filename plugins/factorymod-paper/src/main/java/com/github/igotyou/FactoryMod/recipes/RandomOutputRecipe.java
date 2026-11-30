package com.github.igotyou.FactoryMod.recipes;

import com.github.igotyou.FactoryMod.FactoryMod;
import com.github.igotyou.FactoryMod.factories.FurnCraftChestFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Random;

import com.github.igotyou.FactoryMod.utility.MultiInventoryWrapper;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import vg.civcraft.mc.civmodcore.inventory.items.ItemMap;
import vg.civcraft.mc.civmodcore.inventory.items.ItemUtils;
import vg.civcraft.mc.civmodcore.ui.CivText;
import com.github.igotyou.FactoryMod.utility.FMText;
import net.kyori.adventure.text.Component;

public class RandomOutputRecipe extends InputRecipe {

    private Map<ItemMap, Double> outputs;
    private static Random rng;
    private ItemMap lowestChanceMap;
    private ItemMap displayOutput;

    public RandomOutputRecipe(String identifier, String name, int productionTime, ItemMap input,
                              Map<ItemMap, Double> outputs, ItemMap displayOutput) {
        super(identifier, name, productionTime, input);
        this.outputs = outputs;
        if (rng == null) {
            rng = new Random();
        }
        if (displayOutput == null) {
            for (Entry<ItemMap, Double> entry : outputs.entrySet()) {
                if (lowestChanceMap == null) {
                    lowestChanceMap = entry.getKey();
                    continue;
                }
                if (entry.getValue() < outputs.get(lowestChanceMap)) {
                    lowestChanceMap = entry.getKey();
                }
            }
            if (lowestChanceMap == null) {
                lowestChanceMap = new ItemMap(new ItemStack(Material.STONE));
            }
            this.displayOutput = lowestChanceMap;
        } else {
            lowestChanceMap = displayOutput;
            this.displayOutput = displayOutput;
        }
    }

    @Override
    public boolean applyEffect(Inventory inputInv, Inventory outputInv, FurnCraftChestFactory fccf) {
        MultiInventoryWrapper combo = new MultiInventoryWrapper(inputInv, outputInv);
        logBeforeRecipeRun(combo, fccf);
        ItemMap toRemove = input.clone();
        if (!allOutputsFit(outputInv)) {
            return false;
        }
        ItemMap toAdd = getRandomOutput();
        if (toAdd == null) {
            FactoryMod.getInstance().warning("Unable to find a random item to output. Recipe execution was cancelled," + fccf.getLogData());
            return false;
        }
        toAdd = toAdd.clone();
        if (!toRemove.isContainedIn(inputInv)) {
            return false;
        }
        if (!toRemove.removeSafelyFrom(inputInv)) {
            return false;
        }

        List<ItemStack> insertedOutput = new ArrayList<>();
        if (!addOutputToInventorySafely(toAdd, outputInv, insertedOutput)) {
            rollbackOutput(outputInv, insertedOutput);
            restoreInput(toRemove, inputInv, fccf);
            return false;
        }
        logAfterRecipeRun(combo, fccf);
        return true;
    }

    public Map<ItemMap, Double> getOutputs() {
        return outputs;
    }

    public ItemMap getRandomOutput() {
        double random = rng.nextDouble();
        double count = 0.0;
        for (Entry<ItemMap, Double> entry : outputs.entrySet()) {
            Double chance = entry.getValue();
            if (chance == null || chance <= 0.0) {
                continue;
            }
            count += chance;
            if (count >= random) {
                return entry.getKey();
            }
        }
        return null;
    }

    private boolean allOutputsFit(Inventory outputInv) {
        for (Entry<ItemMap, Double> entry : outputs.entrySet()) {
            Double chance = entry.getValue();
            if (chance == null || chance <= 0.0) {
                continue;
            }
            if (!canFitInOutput(entry.getKey(), outputInv)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public Material getRecipeRepresentationMaterial() {
        return displayOutput.getItemStackRepresentation().get(0).getType();
    }

    @Override
    public List<ItemStack> getInputRepresentation(Inventory i, FurnCraftChestFactory fccf) {
        if (i == null) {
            return input.getItemStackRepresentation();
        }
        return createLoredStacksForInfo(i);
    }

    @Override
    public List<ItemStack> getOutputRepresentation(Inventory i, FurnCraftChestFactory fccf) {
        List<ItemStack> items = lowestChanceMap.getItemStackRepresentation();
        for (ItemStack is : items) {
            FMText.lore(is, CivText.info("Randomized output"));
        }
        return items;
    }

    @Override
    public EffectFeasibility evaluateEffectFeasibility(Inventory inputInv, Inventory outputInv) {
        if (allOutputsFit(outputInv)) {
            return new EffectFeasibility(true, null);
        }
        return new EffectFeasibility(false, "it ran out of storage space");
    }

    @Override
    public String getTypeIdentifier() {
        return "RANDOM";
    }

    public ItemMap getDisplayMap() {
        return lowestChanceMap;
    }

    @Override
    public List<String> getTextualOutputRepresentation(Inventory i, FurnCraftChestFactory fccf) {
        return Arrays.asList("A random item");
    }

}
