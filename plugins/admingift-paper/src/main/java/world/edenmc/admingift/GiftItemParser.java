package world.edenmc.admingift;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.Nullable;
import vg.civcraft.mc.civmodcore.inventory.CustomItem;
import vg.civcraft.mc.civmodcore.inventory.items.ItemMap;

/**
 * Parses a gift's items section. Each entry is one of:
 * <ul>
 *     <li>a plain item: {@code material} plus optional {@code amount}, {@code name} and {@code lore}</li>
 *     <li>a custom player head: {@code head: {texture, name, lore}} plus an optional {@code amount}</li>
 *     <li>a CivModCore custom item: {@code custom-key} plus an optional {@code amount}</li>
 *     <li>a serialized ItemStack</li>
 * </ul>
 */
public final class GiftItemParser {

    private static final String TEXTURE_URL_PREFIX = "http";

    private GiftItemParser() {
    }

    public static ItemMap parse(@Nullable ConfigurationSection items) {
        ItemMap result = new ItemMap();
        if (items == null) {
            return result;
        }
        for (String key : items.getKeys(false)) {
            ConfigurationSection entry = items.getConfigurationSection(key);
            if (entry != null && entry.isConfigurationSection("head")) {
                result.addItemAmount(parseHead(key, entry.getConfigurationSection("head")),
                    entry.getInt("amount", 1));
            } else if (entry != null && entry.isString("material")) {
                result.addItemAmount(parseMaterial(key, entry), entry.getInt("amount", 1));
            } else if (entry != null && entry.isString("custom-key")) {
                String customKey = entry.getString("custom-key");
                ItemStack item = CustomItem.getCustomItem(customKey);
                if (item == null) {
                    throw new IllegalArgumentException("Unknown custom item key " + customKey);
                }
                result.addItemAmount(item, entry.getInt("amount", 1));
            } else {
                ItemStack item = items.getItemStack(key);
                if (item == null || item.isEmpty()) {
                    throw new IllegalArgumentException("Item '" + key
                        + "' is not a material, head, custom item or ItemStack");
                }
                result.addItemStack(item);
            }
        }
        return result;
    }

    private static ItemStack parseHead(String key, ConfigurationSection head) {
        String texture = head.getString("texture");
        if (texture == null || texture.isBlank()) {
            throw new IllegalArgumentException("Head '" + key + "' has no texture");
        }
        String encoded = encodeTexture(texture.trim());

        // Derive the profile id from the texture, so identical heads given at different times stack together
        UUID id = UUID.nameUUIDFromBytes(encoded.getBytes(StandardCharsets.UTF_8));
        PlayerProfile profile = Bukkit.createProfile(id, null);
        profile.setProperty(new ProfileProperty("textures", encoded));

        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        item.editMeta(SkullMeta.class, meta -> meta.setPlayerProfile(profile));
        applyNameAndLore(item, head);
        return item;
    }

    private static ItemStack parseMaterial(String key, ConfigurationSection entry) {
        String name = entry.getString("material");
        Material material = Material.matchMaterial(name);
        if (material == null || !material.isItem() || material.isAir()) {
            throw new IllegalArgumentException("Item '" + key + "' has unknown material " + name);
        }
        ItemStack item = new ItemStack(material);
        applyNameAndLore(item, entry);
        return item;
    }

    private static void applyNameAndLore(ItemStack item, ConfigurationSection section) {
        String name = section.getString("name");
        // A single line of lore can be written as a plain string instead of a list
        List<String> lore = section.isString("lore")
            ? List.of(section.getString("lore"))
            : section.getStringList("lore");
        if (name == null && lore.isEmpty()) {
            return;
        }
        item.editMeta(meta -> {
            if (name != null) {
                meta.displayName(miniMessage(name));
            }
            if (!lore.isEmpty()) {
                meta.lore(lore.stream().map(GiftItemParser::miniMessage).toList());
            }
        });
    }

    /**
     * Accepts either the base64 "textures" value or a textures.minecraft.net skin URL.
     */
    private static String encodeTexture(String texture) {
        if (!texture.startsWith(TEXTURE_URL_PREFIX)) {
            try {
                Base64.getDecoder().decode(texture);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Head texture is neither a URL nor valid base64");
            }
            return texture;
        }
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + texture + "\"}}}";
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    private static Component miniMessage(String text) {
        // Item names and lore are italic by default, which config authors rarely want
        return MiniMessage.miniMessage().deserialize(text)
            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }
}
