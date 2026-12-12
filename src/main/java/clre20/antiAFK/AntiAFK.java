package clre20.antiAFK;

import clre20.antiAFK.afk.AfkManager;
import clre20.antiAFK.afk.AfkTracker;
import clre20.antiAFK.afk.Challenge;
import clre20.antiAFK.command.AntiAFKCommand;
import clre20.antiAFK.config.ConfigManager;
import clre20.antiAFK.config.MessageManager;
import clre20.antiAFK.cooldown.CommandCooldown;
import clre20.antiAFK.gui.GuiListener;
import clre20.antiAFK.gui.GuiManager;
import clre20.antiAFK.listener.ActivityListener;
import clre20.antiAFK.listener.SelectionListener;
import clre20.antiAFK.region.RegionManager;
import clre20.antiAFK.region.SelectionManager;
import clre20.antiAFK.update.UpdateChecker;
import clre20.antiAFK.update.UpdateListener;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * AntiAFK 主類別。
 */
public final class AntiAFK extends JavaPlugin {

    private ConfigManager configManager;
    private MessageManager messageManager;
    private RegionManager regionManager;
    private SelectionManager selectionManager;
    private AfkManager afkManager;
    private AfkTracker tracker;
    private Challenge challenge;
    private CommandCooldown commandCooldown;
    private GuiManager guiManager;
    private UpdateChecker updateChecker;

    @Override
    public void onEnable() {
        clre20.antiAFK.config.ConsoleText.init(this);
        configManager = new ConfigManager(this);
        messageManager = new MessageManager(this);
        configManager.load();
        messageManager.load();

        regionManager = new RegionManager(this);
        regionManager.load();
        regionManager.startAutoSave();

        selectionManager = new SelectionManager();
        tracker = new AfkTracker(this, () -> configManager.getTrackerSettings());
        tracker.register();
        challenge = new Challenge(this, tracker, new Challenge.Texts() {
            @Override
            public void prompt(org.bukkit.entity.Player player, Challenge.Type type, int seconds) {
                String key = "challenge." + type.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
                String s = String.valueOf(seconds);
                messageManager.send(player, "challenge.chat", "action", messageManager.raw(key), "seconds", s);
                player.showTitle(net.kyori.adventure.title.Title.title(
                        messageManager.component("challenge.title", "seconds", s),
                        messageManager.component(key, "seconds", s),
                        net.kyori.adventure.title.Title.Times.times(java.time.Duration.ofMillis(250),
                                java.time.Duration.ofSeconds(Math.min(seconds, 10)), java.time.Duration.ofMillis(500))));
            }

            @Override
            public void passed(org.bukkit.entity.Player player) {
                messageManager.send(player, "challenge.passed");
            }

            @Override
            public void failed(org.bukkit.entity.Player player) {
                messageManager.send(player, "challenge.failed");
            }
        });
        challenge.register();
        commandCooldown = new CommandCooldown(this);
        afkManager = new AfkManager(this);
        guiManager = new GuiManager(this);
        updateChecker = new UpdateChecker(this);

        getServer().getPluginManager().registerEvents(new ActivityListener(this), this);
        getServer().getPluginManager().registerEvents(commandCooldown, this);
        getServer().getPluginManager().registerEvents(new SelectionListener(this), this);
        getServer().getPluginManager().registerEvents(new GuiListener(this), this);
        getServer().getPluginManager().registerEvents(new UpdateListener(this), this);

        PluginCommand command = getCommand("antiafk");
        if (command != null) {
            AntiAFKCommand executor = new AntiAFKCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }

        afkManager.start();
        commandCooldown.start();

        if (getServer().getPluginManager().isPluginEnabled("HttpHub") && clre20.httpHub.api.HttpHubAPI.isAvailable()) {
            if (configManager.isUpdateCheckOnStartup()) clre20.httpHub.api.HttpHubAPI.registerUpdateCheck(this, "clre20/AntiAFK", getPluginMeta().getVersion(), "antiafk.version", null);
        } else if (configManager.isUpdateCheckOnStartup()) {
            updateChecker.checkOnStartup();
        }
        getLogger().info(clre20.antiAFK.config.ConsoleText.t("enabled", "version", getPluginMeta().getVersion()));
    }

    @Override
    public void onDisable() {
        if (afkManager != null) {
            afkManager.stop();
        }
        if (commandCooldown != null) {
            commandCooldown.stop();
        }
        if (challenge != null) {
            challenge.clear();
        }
        if (tracker != null) {
            tracker.clear();
        }
        if (guiManager != null) {
            guiManager.closeAll();
        }
        getServer().getScheduler().cancelTasks(this);
        if (regionManager != null) {
            regionManager.saveNow();
        }
        if (selectionManager != null) {
            selectionManager.clearAll();
        }
        if (updateChecker != null) {
            updateChecker.shutdown();
        }
    }

    /**
     * 重新讀取 config.yml / messages.yml，並自動補齊缺失項目。
     */
    public void reloadAll() {
        configManager.load();
        messageManager.load();
        regionManager.startAutoSave();
        commandCooldown.onReload();
        afkManager.restart();
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public MessageManager getMessageManager() {
        return messageManager;
    }

    public RegionManager getRegionManager() {
        return regionManager;
    }

    public SelectionManager getSelectionManager() {
        return selectionManager;
    }

    public AfkManager getAfkManager() {
        return afkManager;
    }

    public Challenge getChallenge() {
        return challenge;
    }

    public AfkTracker getTracker() {
        return tracker;
    }

    public GuiManager getGuiManager() {
        return guiManager;
    }

    public UpdateChecker getUpdateChecker() {
        return updateChecker;
    }
}
