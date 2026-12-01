package world.edenmc.civenchants.enchant.impl;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;
import vg.civcraft.mc.civmodcore.inventory.items.ItemUtils;
import world.edenmc.civenchants.api.CustomEnchant;

/**
 * Tools that eat what they mine and turn it into compacted items.
 *
 * <p>When the tool is the right one for the block it breaks, each drop of a configured material has a chance
 * per level of disappearing into the tool's store instead of dropping. Once a full stack of a material is stored, a crate is taken from the player's inventory
 * and one compacted item of that material is dropped, made the same way FactoryMod's compactor makes them so
 * the two stack and decompact alike. Without a crate the store can't be emptied, so nothing more is eaten
 * until the player carries one.
 *
 * <p>The store lives on the tool, so it travels with it.
 */
public class CompactorEnchant extends CustomEnchant {

    private static final List<Double> DEFAULT_CHANCES = List.of(0.33, 0.66, 1.0);
    private static final List<String> DEFAULT_MATERIALS = List.of("STONE", "COBBLESTONE", "DEEPSLATE",
        "COBBLED_DEEPSLATE", "NETHERRACK", "#minecraft:dirt", "SAND", "GRAVEL", "#minecraft:logs");

    private List<Double> chances = DEFAULT_CHANCES;
    private Set<Material> materials = EnumSet.noneOf(Material.class);
    private Material crateMaterial = Material.CHEST;
    private String crateLore = "Crate";
    private String compactedLore = "Compacted Item";

    public CompactorEnchant() {
        super("compactor", "Compactor", "Eats materials and compacts it using crates", 3);
    }

    @Override
    public boolean canEnchant(@NotNull Material material) {
        return Tag.ITEMS_PICKAXES.isTagged(material) || Tag.ITEMS_SHOVELS.isTagged(material) || Tag.ITEMS_AXES.isTagged(material);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        int level = this.getLevel(tool);
        // Only the tool meant for the block compacts it, so a pickaxe doesn't eat logs meant for an axe
        if (level <= 0 || !this.isMineableWith(event.getBlockState().getType(), tool.getType())) {
            return;
        }
        double chance = this.chances.get(Math.min(level, this.chances.size()) - 1);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        // Every drop's count is written to this meta, then the tool is updated once at the end
        ItemMeta meta = tool.getItemMeta();
        boolean ateAny = false;

        Iterator<Item> drops = event.getItems().iterator();
        while (drops.hasNext()) {
            ItemStack drop = drops.next().getItemStack();
            if (!this.materials.contains(drop.getType()) || drop.hasItemMeta() || random.nextDouble() >= chance) {
                continue;
            }
            if (this.eat(player, meta.getPersistentDataContainer(), drop,
                event.getBlock().getLocation().toCenterLocation())) {
                drops.remove();
                ateAny = true;
            }
        }
        if (ateAny) {
            tool.setItemMeta(meta);
            player.getInventory().setItemInMainHand(tool);
        }
    }

    @Override
    protected void loadSettings(@NotNull ConfigurationSection section) {
        List<Double> chances = section.getDoubleList("chance-per-level");
        this.chances = chances.isEmpty() ? DEFAULT_CHANCES : chances;

        List<String> entries = section.isList("materials") ? section.getStringList("materials") : DEFAULT_MATERIALS;
        this.materials = EnumSet.noneOf(Material.class);
        for (String entry : entries) {
            Set<Material> matched = this.parseMaterials(entry);
            if (matched.isEmpty()) {
                Bukkit.getLogger().warning("[CivEnchants] Ignoring unknown compactor material or tag " + entry);
            }
            this.materials.addAll(matched);
        }

        Material crate = Material.matchMaterial(section.getString("crate.material", "CHEST"));
        this.crateMaterial = crate != null ? crate : Material.CHEST;
        this.crateLore = section.getString("crate.lore", "Crate");
        this.compactedLore = section.getString("compacted-lore", "Compacted Item");
    }

    /**
     * Whether the block is one the tool type is made for, by vanilla's mineable tags. Vanilla's preferred tool
     * check can't be used: blocks like gravel drop with any tool, so it accepts every tool for them.
     */
    private boolean isMineableWith(Material block, Material tool) {
        if (Tag.ITEMS_PICKAXES.isTagged(tool)) {
            return Tag.MINEABLE_PICKAXE.isTagged(block);
        }
        if (Tag.ITEMS_SHOVELS.isTagged(tool)) {
            return Tag.MINEABLE_SHOVEL.isTagged(block);
        }
        if (Tag.ITEMS_AXES.isTagged(tool)) {
            return Tag.MINEABLE_AXE.isTagged(block);
        }
        return false;
    }

    /**
     * The items a config entry names: a single item like {@code cobblestone}, or every item in an item tag
     * like {@code #minecraft:logs}. Empty if the entry names nothing.
     */
    private Set<Material> parseMaterials(String entry) {
        if (entry.startsWith("#")) {
            NamespacedKey key = NamespacedKey.fromString(entry.substring(1).toLowerCase(Locale.ROOT));
            Tag<Material> tag = key == null ? null : Bukkit.getTag(Tag.REGISTRY_ITEMS, key, Material.class);
            return tag == null ? Set.of() : tag.getValues();
        }
        Material material = Material.matchMaterial(entry);
        return material != null && material.isItem() ? Set.of(material) : Set.of();
    }

    /**
     * Adds the drop to the tool's store, compacting a full stack into a crate. Returns false if it couldn't be
     * eaten.
     */
    private boolean eat(Player player, PersistentDataContainer pdc, ItemStack drop, Location location) {
        Material material = drop.getType();
        int stackSize = material.getMaxStackSize();
        NamespacedKey key = this.storeKey(material);
        int stored = pdc.getOrDefault(key, PersistentDataType.INTEGER, 0) + drop.getAmount();

        if (stored >= stackSize) {
            if (!this.takeCrate(player.getInventory())) {
                player.sendActionBar(Component.text("Compactor is full: carry a crate to compact "
                    + this.displayName(material), NamedTextColor.RED));
                return false;
            }
            stored -= stackSize;
            location.getWorld().dropItemNaturally(location, this.compacted(material));
        }

        if (stored > 0) {
            pdc.set(key, PersistentDataType.INTEGER, stored);
        } else {
            pdc.remove(key);
        }
        player.sendActionBar(Component.text("Compactor: " + stored + "/" + stackSize + " "
            + this.displayName(material), NamedTextColor.GRAY));
        return true;
    }

    /** One compacted item standing for a stack, matching FactoryMod's compactor output. */
    private ItemStack compacted(Material material) {
        ItemStack compacted = new ItemStack(material, 1);
        ItemUtils.addLore(compacted, this.compactedLore);
        return compacted;
    }

    private boolean takeCrate(PlayerInventory inventory) {
        ItemStack[] contents = inventory.getStorageContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (this.isCrate(item)) {
                item.setAmount(item.getAmount() - 1);
                inventory.setItem(slot, item.getAmount() > 0 ? item : null);
                return true;
            }
        }
        return false;
    }

    private boolean isCrate(ItemStack item) {
        return item != null && item.getType() == this.crateMaterial
            && ItemUtils.getLore(item).contains(this.crateLore);
    }

    private NamespacedKey storeKey(Material material) {
        return new NamespacedKey("civenchants", "compactor_" + material.getKey().getKey());
    }

    private String displayName(Material material) {
        String name = material.getKey().getKey().replace('_', ' ');
        List<String> words = new ArrayList<>();
        for (String word : name.split(" ")) {
            words.add(word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1));
        }
        return String.join(" ", words);
    }
}
