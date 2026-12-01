package world.edenmc.civenchants.commands;

import co.aikar.commands.BukkitCommandCompletionContext;
import co.aikar.commands.CommandCompletions;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import vg.civcraft.mc.civmodcore.commands.CommandManager;
import world.edenmc.civenchants.api.CivEnchantsAPI;
import world.edenmc.civenchants.api.CustomEnchant;
import world.edenmc.civenchants.enchant.EnchantManager;

public class CivEnchantsCommandManager extends CommandManager {

    private final EnchantManager enchantManager;

    public CivEnchantsCommandManager(Plugin plugin, EnchantManager enchantManager) {
        super(plugin);
        this.enchantManager = enchantManager;
        this.init();
    }

    @Override
    public void registerCommands() {
        this.registerCommand(new CivEnchantsCommand(this.enchantManager));
    }

    @Override
    public void registerCompletions(@NotNull CommandCompletions<BukkitCommandCompletionContext> completions) {
        super.registerCompletions(completions);
        completions.registerCompletion("civenchants",
            context -> CivEnchantsAPI.getRegisteredEnchants().stream().map(CustomEnchant::getId).toList());
    }
}
