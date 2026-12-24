package world.edenmc.admingift;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;
import vg.civcraft.mc.civmodcore.config.ConfigParser;
import vg.civcraft.mc.civmodcore.inventory.items.ItemMap;

/**
 * Parses the gifts section of the config.
 */
public final class GiftConfig extends ConfigParser {

    // Redemptions are stored as a comma separated set, so keep keys to characters that never need escaping
    private static final Pattern VALID_KEY = Pattern.compile("[a-z0-9_-]+");

    private final Map<String, Gift> gifts = new LinkedHashMap<>();
    private ZoneId timezone = ZoneId.systemDefault();

    public GiftConfig(AdminGift plugin) {
        super(plugin);
    }

    @Override
    protected boolean parseInternal(ConfigurationSection config) {
        String zone = config.getString("timezone");
        if (zone != null && !zone.isBlank()) {
            try {
                this.timezone = ZoneId.of(zone.trim());
            } catch (DateTimeException e) {
                this.logger.warning("Unknown timezone '" + zone + "', no gifts loaded");
                return false;
            }
        }
        ConfigurationSection section = config.getConfigurationSection("gifts");
        if (section == null) {
            this.logger.warning("No gifts section in config, no gifts can be redeemed");
            return true;
        }
        for (String rawKey : section.getKeys(false)) {
            String key = rawKey.toLowerCase(Locale.ROOT);
            if (!VALID_KEY.matcher(key).matches()) {
                this.logger.warning("Skipping gift '" + rawKey + "': keys may only use a-z, 0-9, '_' and '-'");
                continue;
            }
            if (this.gifts.containsKey(key)) {
                this.logger.warning("Skipping gift '" + rawKey + "': another gift already uses the key " + key);
                continue;
            }
            ConfigurationSection giftSection = section.getConfigurationSection(rawKey);
            if (giftSection == null) {
                this.logger.warning("Skipping gift '" + rawKey + "': it is not a section");
                continue;
            }
            // getBoolean would quietly fall back to enabled on a typo
            if (giftSection.isSet("enabled") && !giftSection.isBoolean("enabled")) {
                this.logger.warning("Skipping gift '" + rawKey + "': enabled must be true or false");
                continue;
            }
            ItemMap items;
            GiftDates dates;
            try {
                dates = GiftDates.parse(giftSection.get("dates"));
                items = GiftItemParser.parse(giftSection.getConfigurationSection("items"));
            } catch (IllegalArgumentException e) {
                this.logger.warning("Skipping gift '" + rawKey + "': " + e.getMessage());
                continue;
            }
            if (items.getTotalItemAmount() <= 0) {
                this.logger.warning("Skipping gift '" + rawKey + "': it has no items");
                continue;
            }
            this.gifts.put(key, new Gift(key, items, giftSection.getString("message"),
                giftSection.getString("permission"), giftSection.getBoolean("enabled", true), dates));
        }
        this.logger.info("Loaded " + this.gifts.size() + " gift(s)");
        return true;
    }

    @Override
    public void reset() {
        super.reset();
        this.gifts.clear();
        this.timezone = ZoneId.systemDefault();
    }

    /**
     * @return The current day in the configured timezone, which gift dates are compared against
     */
    public LocalDate today() {
        return LocalDate.now(this.timezone);
    }

    @Nullable
    public Gift getGift(String key) {
        return this.gifts.get(key.toLowerCase(Locale.ROOT));
    }

    public Collection<Gift> getGifts() {
        return Collections.unmodifiableCollection(this.gifts.values());
    }
}
