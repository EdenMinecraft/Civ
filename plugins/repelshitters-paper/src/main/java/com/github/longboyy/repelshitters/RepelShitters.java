package com.github.longboyy.repelshitters;

import com.github.longboyy.repelshitters.commands.ReloadCommand;
import com.github.longboyy.repelshitters.listeners.CitadelListener;
import com.github.longboyy.repelshitters.listeners.MobListener;
import com.github.longboyy.repelshitters.listeners.PlayerListener;
import com.github.longboyy.repelshitters.listeners.GhastListener;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import vg.civcraft.mc.civmodcore.ACivMod;
import vg.civcraft.mc.civmodcore.commands.CommandManager;
import java.util.Random;

public class RepelShitters extends ACivMod {

    public static final Random RANDOM = new Random();
    private final RepelShittersConfig config;
    private final ActivityManager activityManager;
    private final AutoPotManager autoPotManager;
    private final HappyGhastManager happyGhastManager;
    private final PlayerListener playerListener;
    private final CitadelListener citadelListener;
    private final GhastListener ghastListener;
    private final MobListener mobListener;
    private CommandManager commandManager;

    public RepelShitters() {
        this.config = new RepelShittersConfig(this);
        this.activityManager = new ActivityManager(this);
        this.autoPotManager = new AutoPotManager(this);
        this.happyGhastManager = new HappyGhastManager(this);
        this.playerListener = new PlayerListener(this);
        this.citadelListener = new CitadelListener(this);
        this.ghastListener = new GhastListener(this);
        this.mobListener = new MobListener();
    }

    @Override
    public void onEnable() {
        super.onEnable();
        if (!this.config.parse()) {
            this.disable();
            return;
        }
        this.autoPotManager.registerSettings();
        if (this.getServer().getPluginManager().isPluginEnabled("Bastion")) {
            this.happyGhastManager.setBastionHook(new BastionHook(this));
        } else {
            this.getLogger().info("Bastion not found, happy ghast bastion interactions are disabled");
        }
        this.happyGhastManager.startSuppressionTask();
        this.registerListener(this.playerListener);
        this.registerListener(this.citadelListener);
        this.registerListener(this.ghastListener);
        this.registerListener(this.mobListener);
        this.commandManager = new CommandManager(this);
        this.commandManager.init();
        this.commandManager.registerCommand(new ReloadCommand(this));
    }

    @Override
    public void onDisable() {
        super.onDisable();
        this.happyGhastManager.stopSuppressionTask();
        this.commandManager.unregisterCommands();
        HandlerList.unregisterAll(this);
    }

    public RepelShittersConfig getConfigManager() {
        return this.config;
    }

    public ActivityManager getActivityManager() {
        return this.activityManager;
    }

    public AutoPotManager getAutoPotManager() {
        return this.autoPotManager;
    }

    public HappyGhastManager getHappyGhastManager() {
        return this.happyGhastManager;
    }

    public static float calculateScalar(Player player, double initialScalar, double gameTimeWeighting, double joinTimeWeighting, long gameTimeThreshold, long joinTimeThreshold) {
        long playerGameTime = player.getStatistic(Statistic.PLAY_ONE_MINUTE) * 50L;
        long playerJoinTime = System.currentTimeMillis() - player.getFirstPlayed();

        float gameTimeProgress = Math.min(1.0f, (float) playerGameTime / gameTimeThreshold);
        float joinTimeProgress = Math.min(1.0f, (float) playerJoinTime / joinTimeThreshold);

        // Negative weights make no sense, and with no weight at all both count equally instead of dividing by zero
        gameTimeWeighting = Math.max(0, gameTimeWeighting);
        joinTimeWeighting = Math.max(0, joinTimeWeighting);
        if (gameTimeWeighting + joinTimeWeighting <= 0) {
            gameTimeWeighting = 1;
            joinTimeWeighting = 1;
        }
        double totalWeight = gameTimeWeighting + joinTimeWeighting;
        double weightedProgress = ((gameTimeProgress * gameTimeWeighting) + (joinTimeProgress * joinTimeWeighting)) / totalWeight;

        return (float) (initialScalar - (initialScalar - 1.0f) * weightedProgress);
    }
}
