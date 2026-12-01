package world.edenmc.civenchants.listeners;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import org.bukkit.GameMode;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.enchantments.EnchantmentOffer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.view.EnchantmentView;
import world.edenmc.civenchants.CivEnchantsConfig;
import world.edenmc.civenchants.api.CustomEnchant;
import world.edenmc.civenchants.enchant.EnchantRegistry;
import world.edenmc.civenchants.enchant.EnchantRules;
import world.edenmc.civenchants.enchant.EnchantStorage;

/**
 * Adds custom enchants at the enchanting table.
 *
 * <p>For items vanilla can enchant, every enabled enchant that fits the item and doesn't conflict with what's
 * on it or being added rolls its {@code table-chance} (or the global {@code enchanting-table.chance}), and
 * every one that succeeds is added, skipping any that conflict with one added before it. Items vanilla can
 * never enchant (no {@code enchantable} component) but that a custom enchant fits are "custom-only": the
 * table offers them three options like vanilla would, and taking one always grants a custom enchant, picked
 * by {@code table-weight} from all that fit, before the others roll their chances as usual.
 *
 * <p> Its level is rolled between 1 and a cap that grows with the
 * experience level cost of the chosen option, reaching the enchant's max level at 30 levels.
 */
public class EnchantingTableListener implements Listener {

    private static final double MAX_TABLE_COST = 30.0;
    private static final int MAX_BOOKSHELVES = 15;

    private final CivEnchantsConfig config;
    private final Logger logger;
    private final ClientResync resync;

    public EnchantingTableListener(CivEnchantsConfig config, Logger logger, ClientResync resync) {
        this.config = config;
        this.logger = logger;
        this.resync = resync;
    }

    /**
     * Paper fires this pre-cancelled for items vanilla can't enchant. Un-cancel it with our own offers when
     * a custom enchant fits the item.
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepare(PrepareItemEnchantEvent event) {
        ItemStack item = event.getItem();
        this.debug(event, "before CivEnchants");
        if (!this.isCustomOnly(item) || this.candidates(item, Set.of()).isEmpty()) {
            this.debug(event, "skipped: customOnly=" + this.isCustomOnly(item));
            return;
        }
        int[] costs = this.offerCosts(event.getEnchanter().getEnchantmentSeed(), event.getEnchantmentBonus());
        EnchantmentOffer[] offers = event.getOffers();
        for (int slot = 0; slot < offers.length && slot < costs.length; slot++) {
            // Like vanilla, an option costing less than its slot number is left disabled. The client always
            // shows a vanilla enchant as the hint, and the server aborts the click without one.
            offers[slot] = costs[slot] < slot + 1
                ? null
                : new EnchantmentOffer(this.config.getCustomOnlyHint(), 1, costs[slot]);
        }
        event.setCancelled(false);
        this.debug(event, "after CivEnchants");
        // The client sees an item it thinks can't be enchanted whenever the table's slots change on its side
        // (adding lapis, for example) and zeroes all three costs; unchanged costs would then stay blank
        this.resync.schedule(event.getEnchanter(), InventoryType.ENCHANTING);
    }

    /** Debug only: what the table will actually show once every plugin has had its say. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPrepareResult(PrepareItemEnchantEvent event) {
        this.debug(event, "final");
    }

    /**
     * Vanilla finds nothing to add to a custom-only item and would abort without charging the player. A
     * level 0 enchant adds nothing to the item but lets the server finish the enchant: it takes the lapis and
     * levels, reseeds the table and plays the sound.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEnchantCustomOnly(EnchantItemEvent event) {
        if (event.getEnchantsToAdd().isEmpty() && this.isCustomOnly(event.getItem())
            && !this.candidates(event.getItem(), Set.of()).isEmpty()) {
            event.getEnchantsToAdd().put(event.getEnchantmentHint(), 0);
        }
    }

    // MONITOR because the item is changed in place: if anything cancelled the enchant after us, the item would
    // keep the custom enchant without the enchant actually happening
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        if (!this.willGoThrough(event)) {
            return;
        }
        // The event's item mirrors the table slot, so changes to it land on the enchanted item
        ItemStack item = event.getItem();
        boolean customOnly = this.isCustomOnly(item);
        ThreadLocalRandom random = ThreadLocalRandom.current();

        Set<Enchantment> vanillaToAdd = event.getEnchantsToAdd().entrySet().stream()
            .filter(entry -> entry.getValue() > 0)
            .map(Map.Entry::getKey)
            .collect(Collectors.toSet());
        List<CustomEnchant> candidates = this.candidates(item, vanillaToAdd);
        if (candidates.isEmpty()) {
            return;
        }
        double costFraction = Math.min(1.0, this.shownCost(event) / MAX_TABLE_COST);

        // Custom-only items get nothing from vanilla, so one enchant is guaranteed; the rest still roll
        if (customOnly) {
            CustomEnchant guaranteed = this.pickWeighted(candidates, random);
            this.apply(item, guaranteed, costFraction, random);
            candidates.remove(guaranteed);
        }

        // Every other enchant rolls its own chance, in random order so none is favoured when two conflict
        Collections.shuffle(candidates, random);
        for (CustomEnchant enchant : candidates) {
            double chance = enchant.getTableChance().orElse(this.config.getTableChance());
            // Re-checked because an enchant added just before may conflict with this one
            if (random.nextDouble() < chance && EnchantRules.checkApplicable(item, enchant) == null) {
                this.apply(item, enchant, costFraction, random);
            }
        }
    }

    private void debug(PrepareItemEnchantEvent event, String stage) {
        if (!this.config.isDebugEnabled()) {
            return;
        }
        StringBuilder offers = new StringBuilder();
        for (EnchantmentOffer offer : event.getOffers()) {
            offers.append(offer == null ? "-" : offer.getCost() + "/" + offer.getEnchantment().getKey().getKey()).append(' ');
        }
        ItemStack lapis = event.getInventory().getItem(1);
        this.logger.info("[table " + stage + "] " + event.getEnchanter().getName()
            + " item=" + event.getItem().getType()
            + " lapis=" + (lapis == null ? 0 : lapis.getAmount())
            + " shelves=" + event.getEnchantmentBonus()
            + " seed=" + event.getEnchanter().getEnchantmentSeed()
            + " cancelled=" + event.isCancelled()
            + " offers=[ " + offers + "]");
    }

    /** Adds the enchant at a random level, capped by how much of a full 30 level enchant was paid. */
    private void apply(ItemStack item, CustomEnchant enchant, double costFraction, ThreadLocalRandom random) {
        int levelCap = Math.max(1, (int) Math.ceil(enchant.getMaxLevel() * costFraction));
        EnchantStorage.setLevel(item, enchant.getId(), random.nextInt(1, levelCap + 1));
    }

    /** One enchant picked by table-weight. Candidates all have a weight above 0. */
    private CustomEnchant pickWeighted(List<CustomEnchant> candidates, ThreadLocalRandom random) {
        int roll = random.nextInt(candidates.stream().mapToInt(CustomEnchant::getTableWeight).sum());
        for (CustomEnchant enchant : candidates) {
            roll -= enchant.getTableWeight();
            if (roll < 0) {
                return enchant;
            }
        }
        return candidates.getLast();
    }

    /** Enchants the table may add to the item, alongside the given vanilla enchants. */
    private List<CustomEnchant> candidates(ItemStack item, Set<Enchantment> vanillaToAdd) {
        List<CustomEnchant> candidates = new ArrayList<>();
        for (CustomEnchant enchant : EnchantRegistry.all()) {
            if (enchant.isEnabled() && enchant.getTableWeight() > 0 && enchant.getLevel(item) == 0
                && EnchantRules.checkApplicable(item, enchant) == null
                && enchant.conflictingVanillaEnchants().stream().noneMatch(vanillaToAdd::contains)) {
                candidates.add(enchant);
            }
        }
        return candidates;
    }

    /** Item types vanilla can never enchant at the table. */
    private boolean isCustomOnly(ItemStack item) {
        return item != null && !item.isEmpty() && !item.hasData(DataComponentTypes.ENCHANTABLE);
    }

    /**
     * Vanilla's three option costs for the given bookshelf count, seeded by the player's enchantment seed so
     * the offers stay the same until they next enchant something.
     */
    private int[] offerCosts(int seed, int bookshelves) {
        int shelves = Math.min(bookshelves, MAX_BOOKSHELVES);
        Random random = new Random(seed);
        int[] costs = new int[3];
        for (int slot = 0; slot < costs.length; slot++) {
            int base = random.nextInt(8) + 1 + (shelves >> 1) + random.nextInt(shelves + 1);
            costs[slot] = switch (slot) {
                case 0 -> Math.max(base / 3, 1);
                case 1 -> base * 2 / 3 + 1;
                default -> Math.max(base, shelves * 2);
            };
        }
        return costs;
    }

    /**
     * The cost the table showed for the chosen option. The event's exp level cost can't be trusted for this:
     * SimpleAdminHacks' OldEnchanting takes most of the levels itself and rewrites it to the button number.
     */
    private int shownCost(EnchantItemEvent event) {
        if (event.getView() instanceof EnchantmentView view) {
            EnchantmentOffer[] offers = view.getOffers();
            int button = event.whichButton();
            if (button >= 0 && button < offers.length && offers[button] != null) {
                return offers[button].getCost();
            }
        }
        return event.getExpLevelCost();
    }

    /**
     * Mirrors the checks the server makes after the event before it actually enchants the item, so the custom
     * enchant is only added when the enchant really happens.
     */
    private boolean willGoThrough(EnchantItemEvent event) {
        Player player = event.getEnchanter();
        boolean canAfford = player.getGameMode() == GameMode.CREATIVE || player.getLevel() >= event.getExpLevelCost();
        return canAfford && !event.getEnchantsToAdd().isEmpty();
    }
}
