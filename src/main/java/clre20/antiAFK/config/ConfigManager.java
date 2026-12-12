package clre20.antiAFK.config;

import clre20.antiAFK.AntiAFK;
import clre20.antiAFK.afk.AfkTracker;
import clre20.antiAFK.region.ZoneMode;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * config.yml 讀取與防呆。所有值在讀取時就做好範圍限制，執行期間直接使用欄位，不再碰檔案。
 */
public final class ConfigManager {

    /** 單一指令最大長度，避免設定錯誤造成過長指令 */
    private static final int MAX_COMMAND_LENGTH = 512;
    private static final int MAX_COMMANDS_PER_PROFILE = 32;

    private final AntiAFK plugin;

    private int afkTimeSeconds = 300;
    private int actionDelaySeconds = 60;
    private int checkIntervalTicks = 20;
    private AfkTracker.Settings trackerSettings = defaultTrackerSettings();
    private Map<String, Integer> commandCooldowns = Collections.emptyMap();
    private double cooldownMultiplier = 2.0;
    private long cooldownMaxMs = 300_000L;
    private long cooldownGraceMs = 30_000L;
    private double cooldownJitter = 0.2;
    private boolean warningTitle = true;
    private boolean warningChat = true;
    private boolean cancelMessage = true;
    private ZoneMode defaultWorldMode = ZoneMode.ALLOW;
    private int maxRegionsPerWorld = 100;
    private int autoSaveSeconds = 60;
    private int guiTimeStep = 30;
    private String defaultProfile = "default";
    private Map<String, ActionProfile> profiles = Collections.emptyMap();
    private boolean updateCheckOnStartup = true;
    private boolean updateNotifyOnJoin = true;

    public ConfigManager(AntiAFK plugin) {
        this.plugin = plugin;
    }

    public void load() {
        YamlConfiguration cfg = YamlMerger.loadAndMerge(plugin, "config.yml",
                List.of("actions.profiles", "command-cooldown.commands"));

        afkTimeSeconds = clamp(cfg.getInt("afk.afk-time", 300), 10, 86400);
        actionDelaySeconds = clamp(cfg.getInt("afk.action-delay", 60), 0, 86400);
        checkIntervalTicks = clamp(cfg.getInt("afk.check-interval-ticks", 20), 10, 200);
        trackerSettings = new AfkTracker.Settings(
                cfg.getBoolean("afk.count-looking", false),
                (float) clamp(cfg.getDouble("afk.look-threshold", 30), 1, 180, 30),
                cfg.getBoolean("afk.count-chat", true),
                cfg.getBoolean("afk.count-commands", false),
                cfg.getBoolean("afk.teleport-guard.enabled", true),
                clamp(cfg.getInt("afk.teleport-guard.window-seconds", 5), 1, 30) * 1000L,
                clamp(cfg.getInt("afk.time-jitter", 20), 0, 50) / 100.0,
                cfg.getBoolean("afk.pattern-detection.enabled", true),
                clamp(cfg.getInt("afk.pattern-detection.cell-size", 3), 1, 16),
                clamp(cfg.getInt("afk.pattern-detection.score-threshold", 60), 1, 100),
                clamp(cfg.getInt("afk.pattern-detection.score-jitter", 10), 0, 50),
                cfg.getBoolean("afk.challenge.enabled", true),
                clamp(cfg.getInt("afk.challenge.timeout-seconds", 30), 5, 300) * 1000L);
        warningTitle = cfg.getBoolean("afk.warning.title", true);
        warningChat = cfg.getBoolean("afk.warning.chat", true);
        cancelMessage = cfg.getBoolean("afk.warning.cancel-message", true);

        defaultWorldMode = ZoneMode.parse(cfg.getString("worlds.default-mode", "allow"), ZoneMode.ALLOW);

        maxRegionsPerWorld = clamp(cfg.getInt("regions.max-per-world", 100), 1, 1000);
        autoSaveSeconds = clamp(cfg.getInt("regions.auto-save-seconds", 60), 10, 3600);
        guiTimeStep = clamp(cfg.getInt("gui.time-step", 30), 5, 3600);

        Map<String, ActionProfile> loaded = new LinkedHashMap<>();
        ConfigurationSection section = cfg.getConfigurationSection("actions.profiles");
        if (section != null) {
            for (String name : section.getKeys(false)) {
                ConfigurationSection p = section.getConfigurationSection(name);
                if (p == null) {
                    continue;
                }
                List<String> commands = new ArrayList<>();
                for (String c : p.getStringList("commands")) {
                    if (c == null) {
                        continue;
                    }
                    String trimmed = c.trim();
                    if (trimmed.startsWith("/")) {
                        trimmed = trimmed.substring(1);
                    }
                    if (trimmed.isEmpty() || trimmed.length() > MAX_COMMAND_LENGTH) {
                        plugin.getLogger().warning(ConsoleText.t("profile-bad-command", "profile", name));
                        continue;
                    }
                    if (commands.size() >= MAX_COMMANDS_PER_PROFILE) {
                        plugin.getLogger().warning(ConsoleText.t("profile-too-many", "profile", name, "max", MAX_COMMANDS_PER_PROFILE));
                        break;
                    }
                    commands.add(trimmed);
                }
                int repeat = p.getInt("repeat-interval", 0);
                repeat = repeat <= 0 ? 0 : clamp(repeat, 10, 86400);
                loaded.put(name.toLowerCase(Locale.ROOT), new ActionProfile(name.toLowerCase(Locale.ROOT), List.copyOf(commands), repeat));
            }
        }
        if (loaded.isEmpty()) {
            plugin.getLogger().warning(ConsoleText.t("no-profiles"));
            loaded.put("default", new ActionProfile("default", List.of(), 0));
        }
        profiles = Collections.unmodifiableMap(loaded);

        String def = cfg.getString("actions.default-profile", "default");
        defaultProfile = def == null ? "default" : def.toLowerCase(Locale.ROOT);
        if (!profiles.containsKey(defaultProfile)) {
            String first = profiles.keySet().iterator().next();
            plugin.getLogger().warning(ConsoleText.t("default-profile-missing", "profile", first));
            defaultProfile = first;
        }

        Map<String, Integer> cooldowns = new LinkedHashMap<>();
        ConfigurationSection cd = cfg.getConfigurationSection("command-cooldown.commands");
        if (cfg.getBoolean("command-cooldown.enabled", true) && cd != null) {
            for (String raw : cd.getKeys(false)) {
                String name = raw.trim().toLowerCase(Locale.ROOT);
                while (name.startsWith("/")) {
                    name = name.substring(1);
                }
                int seconds = cd.getInt(raw, 0);
                if (name.isEmpty() || name.length() > 64 || name.indexOf(' ') >= 0 || seconds <= 0) {
                    plugin.getLogger().warning(ConsoleText.t("cooldown-invalid", "command", raw));
                    continue;
                }
                cooldowns.put(name, clamp(seconds, 1, 86400));
            }
        }
        commandCooldowns = Collections.unmodifiableMap(cooldowns);
        cooldownMultiplier = clamp(cfg.getDouble("command-cooldown.multiplier", 2.0), 1.0, 10.0, 2.0);
        cooldownMaxMs = clamp(cfg.getInt("command-cooldown.max-seconds", 300), 1, 86400) * 1000L;
        cooldownGraceMs = clamp(cfg.getInt("command-cooldown.grace-seconds", 30), 0, 3600) * 1000L;
        cooldownJitter = clamp(cfg.getInt("command-cooldown.jitter", 20), 0, 50) / 100.0;

        updateCheckOnStartup = cfg.getBoolean("update-checker.check-on-startup", true);
        updateNotifyOnJoin = cfg.getBoolean("update-checker.notify-on-join", true);
    }

    /**
     * 取得動作組；不存在時退回預設動作組。
     */
    public ActionProfile resolveProfile(String name) {
        if (name != null) {
            ActionProfile p = profiles.get(name);
            if (p != null) {
                return p;
            }
        }
        return profiles.get(defaultProfile);
    }

    public List<String> getProfileNames() {
        return new ArrayList<>(profiles.keySet());
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static double clamp(double v, double min, double max, double fallback) {
        return Double.isFinite(v) ? Math.max(min, Math.min(max, v)) : fallback;
    }

    private static AfkTracker.Settings defaultTrackerSettings() {
        return new AfkTracker.Settings(false, 30f, true, false, true, 5000L, 0.2, true, 3, 60, 10, true, 30_000L);
    }

    public int getAfkTimeSeconds() {
        return afkTimeSeconds;
    }

    public int getActionDelaySeconds() {
        return actionDelaySeconds;
    }

    public int getCheckIntervalTicks() {
        return checkIntervalTicks;
    }

    /** 掛機判定設定（與 OnlineReward 共用的算法） */
    public AfkTracker.Settings getTrackerSettings() {
        return trackerSettings;
    }

    /** 指令冷卻：指令名稱（小寫、無 /）→ 秒數；關閉時為空 */
    public Map<String, Integer> getCommandCooldowns() {
        return commandCooldowns;
    }

    /** 連續使用時，冷卻每次乘上的倍數 */
    public double getCooldownMultiplier() {
        return cooldownMultiplier;
    }

    /** 冷卻最長多久（毫秒） */
    public long getCooldownMaxMs() {
        return cooldownMaxMs;
    }

    /** 每次冷卻長度的隨機浮動比例 */
    public double getCooldownJitter() {
        return cooldownJitter;
    }

    /** 冷卻結束後多久內再用算「連續使用」（毫秒） */
    public long getCooldownGraceMs() {
        return cooldownGraceMs;
    }

    public boolean isWarningTitle() {
        return warningTitle;
    }

    public boolean isWarningChat() {
        return warningChat;
    }

    public boolean isCancelMessage() {
        return cancelMessage;
    }

    public ZoneMode getDefaultWorldMode() {
        return defaultWorldMode;
    }

    public int getMaxRegionsPerWorld() {
        return maxRegionsPerWorld;
    }

    public int getAutoSaveSeconds() {
        return autoSaveSeconds;
    }

    public int getGuiTimeStep() {
        return guiTimeStep;
    }

    public String getDefaultProfile() {
        return defaultProfile;
    }

    public boolean isUpdateCheckOnStartup() {
        return updateCheckOnStartup;
    }

    public boolean isUpdateNotifyOnJoin() {
        return updateNotifyOnJoin;
    }

    /**
     * 掛機後執行的動作組。
     *
     * @param commands       以控制台身分執行的指令
     * @param repeatInterval 持續掛機時重複執行的間隔秒數，0 = 不重複
     */
    public record ActionProfile(String name, List<String> commands, int repeatInterval) {
    }
}
