package clre20.antiAFK.afk;

import clre20.antiAFK.AntiAFK;
import clre20.antiAFK.config.ConfigManager;
import clre20.antiAFK.config.MessageManager;
import clre20.antiAFK.region.Region;
import clre20.antiAFK.region.RegionManager;
import clre20.antiAFK.region.ZoneMode;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * 掛機偵測核心。
 * <p>
 * 「有沒有在玩」由 {@link AfkTracker} 判斷（與 OnlineReward 相同的算法）；
 * 這裡只負責範圍判斷、預警與執行指令，集中在一個低頻排程（預設每秒一次）。
 */
public final class AfkManager {

    public static final String BYPASS_PERMISSION = "antiafk.bypass";
    /** 一般 Java 版名稱，以及 Floodgate 常見的 . 前綴 */
    private static final java.util.regex.Pattern SAFE_NAME = java.util.regex.Pattern.compile("\\.?[A-Za-z0-9_]{1,16}");

    /** 行為偵測重新判斷的間隔 */
    private static final long PATTERN_RECHECK_MS = 5000L;
    /** 抽查失敗後多久內不再抽查（直接預警） */
    private static final long CHALLENGE_FAIL_MS = 600_000L;

    private final AntiAFK plugin;
    private final Map<UUID, AfkState> states = new ConcurrentHashMap<>();
    private BukkitTask task;

    public AfkManager(AntiAFK plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ 生命週期

    public void start() {
        stopTask();
        long period = plugin.getConfigManager().getCheckIntervalTicks();
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, period, period);
    }

    public void restart() {
        start();
    }

    public void stop() {
        stopTask();
        states.clear();
    }

    private void stopTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    public void track(UUID uuid) {
        states.put(uuid, new AfkState());
    }

    public void untrack(UUID uuid) {
        states.remove(uuid);
    }

    /** 給 /antiafk check 使用：玩家已閒置的秒數 */
    public long getIdleSeconds(UUID uuid) {
        return plugin.getTracker().idleMillis(uuid, System.currentTimeMillis()) / 1000L;
    }

    // ------------------------------------------------------------------ 判定

    private void tick() {
        ConfigManager cfg = plugin.getConfigManager();
        RegionManager regions = plugin.getRegionManager();
        AfkTracker tracker = plugin.getTracker();
        long now = System.currentTimeMillis();
        long actionDelayMs = cfg.getActionDelaySeconds() * 1000L;

        // 先收集要執行的動作，迴圈結束後再執行，避免踢人等指令在走訪玩家清單時修改它
        List<PendingAction> pending = null;

        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            AfkState state = states.computeIfAbsent(uuid, k -> new AfkState());

            if (player.hasPermission(BYPASS_PERMISSION)) {
                state.reset();
                continue;
            }

            Location loc = player.getLocation();
            RegionManager.ZoneResult zone = regions.resolve(loc.getWorld().getName(),
                    loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());

            if (zone.mode() == ZoneMode.ALLOW) {
                // 走進可掛機區：暫停倒數但不重置，避免「快被處置就躲回家、再回來重新計時」；
                // 只有真的恢復活動才取消
                if (state.stage != AfkState.Stage.NORMAL
                        && tracker.idleMillis(uuid, now) < tracker.afkWindow(uuid, state.windowMs)
                        && !patternAfk(tracker, state, uuid, now, state.windowMs)) {
                    if (state.stage == AfkState.Stage.WARNED && cfg.isCancelMessage()) {
                        plugin.getMessageManager().send(player, "afk.cancelled");
                    }
                    state.reset();
                    tracker.reroll(uuid);
                }
                continue;
            }

            Region region = zone.region();
            int afkSeconds = region != null && region.getAfkTime() != Region.USE_GLOBAL_TIME
                    ? region.getAfkTime() : cfg.getAfkTimeSeconds();
            long windowMs = afkSeconds * 1000L;
            // 閒置時間每一輪隨機浮動；行為偵測可疑時先抽查
            boolean afk = tracker.idleMillis(uuid, now) >= tracker.afkWindow(uuid, windowMs)
                    || patternAfkChecked(player, cfg, tracker, state, now, windowMs);

            // 已預警或已執行後，不再判定為掛機（有在玩、或行為偵測不再成立）→ 重置
            if (!afk) {
                if (state.stage != AfkState.Stage.NORMAL) {
                    if (state.stage == AfkState.Stage.WARNED && cfg.isCancelMessage()) {
                        plugin.getMessageManager().send(player, "afk.cancelled");
                    }
                    state.reset();
                    tracker.reroll(uuid);
                }
                continue;
            }

            switch (state.stage) {
                case NORMAL -> {
                    state.stage = AfkState.Stage.WARNED;
                    state.stageStart = now;
                    state.windowMs = windowMs;
                    sendWarning(player, cfg);
                }
                case WARNED -> {
                    if (now - state.stageStart >= actionDelayMs) {
                        ConfigManager.ActionProfile profile =
                                cfg.resolveProfile(region != null ? region.getProfile() : null);
                        state.stage = AfkState.Stage.PUNISHED;
                        state.stageStart = now;
                        state.nextRepeatAt = profile.repeatInterval() > 0
                                ? now + profile.repeatInterval() * 1000L : Long.MAX_VALUE;
                        if (pending == null) {
                            pending = new ArrayList<>();
                        }
                        pending.add(new PendingAction(player.getName(), uuid, region, loc.getWorld().getName(), profile));
                    }
                }
                case PUNISHED -> {
                    if (now >= state.nextRepeatAt) {
                        ConfigManager.ActionProfile profile =
                                cfg.resolveProfile(region != null ? region.getProfile() : null);
                        state.nextRepeatAt = profile.repeatInterval() > 0
                                ? now + profile.repeatInterval() * 1000L : Long.MAX_VALUE;
                        if (pending == null) {
                            pending = new ArrayList<>();
                        }
                        pending.add(new PendingAction(player.getName(), uuid, region, loc.getWorld().getName(), profile));
                    }
                }
            }
        }

        if (pending != null) {
            for (PendingAction action : pending) {
                execute(action);
            }
        }
    }

    /** 行為偵測每 PATTERN_RECHECK_MS 才重新判斷一次，其餘時間沿用上次結果。 */
    private static boolean patternAfk(AfkTracker tracker, AfkState state, UUID uuid, long now, long windowMs) {
        if (now >= state.patternNextAt) {
            state.patternAfk = tracker.patternAfk(uuid, now, windowMs);
            state.patternNextAt = now + PATTERN_RECHECK_MS;
        }
        return state.patternAfk;
    }

    /**
     * 行為偵測判定掛機時：已預警的直接算；開啟抽查時先抽查，抽查中與通過後一段時間不算，失敗才算。
     */
    private boolean patternAfkChecked(Player player, ConfigManager cfg, AfkTracker tracker, AfkState state,
                                      long now, long windowMs) {
        UUID uuid = player.getUniqueId();
        if (!patternAfk(tracker, state, uuid, now, windowMs)) {
            return false;
        }
        AfkTracker.Settings s = cfg.getTrackerSettings();
        if (state.stage != AfkState.Stage.NORMAL || !s.challengeEnabled() || now < state.challengeFailedUntil) {
            return true;
        }
        if (now < state.challengePassedUntil) {
            return false;
        }
        Challenge challenge = plugin.getChallenge();
        if (!challenge.active(uuid)) {
            challenge.start(player, s.challengeTimeoutMs(), () -> {
                // 通過：重新收集行為資料，這段時間內不再因行為偵測處置
                AfkState st = states.get(uuid);
                tracker.resetPattern(uuid);
                tracker.reroll(uuid);
                if (st != null) {
                    long t = System.currentTimeMillis();
                    st.patternAfk = false;
                    st.patternNextAt = 0L;
                    st.challengePassedUntil = t + windowMs;
                }
            }, () -> {
                AfkState st = states.get(uuid);
                if (st != null) {
                    st.challengeFailedUntil = System.currentTimeMillis() + CHALLENGE_FAIL_MS;
                }
            });
        }
        return false;
    }

    private void sendWarning(Player player, ConfigManager cfg) {
        MessageManager msg = plugin.getMessageManager();
        String seconds = String.valueOf(cfg.getActionDelaySeconds());
        if (cfg.isWarningChat()) {
            msg.send(player, "afk.warning-chat", "seconds", seconds);
        }
        if (cfg.isWarningTitle()) {
            player.showTitle(Title.title(
                    msg.component("afk.warning-title", "seconds", seconds),
                    msg.component("afk.warning-subtitle", "seconds", seconds),
                    Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(3), Duration.ofMillis(500))));
        }
    }

    private void execute(PendingAction action) {
        ConsoleCommandSender console = Bukkit.getConsoleSender();
        String regionName = action.region() != null
                ? action.region().getName()
                : plugin.getMessageManager().raw("placeholder.no-region");
        // 防止指令注入：名稱含有非常規字元（例如 @a、空白、分號）時改用 UUID，
        // 避免在關閉名稱驗證的伺服器上被當成目標選擇器或多餘參數
        String safeName = SAFE_NAME.matcher(action.playerName()).matches()
                ? action.playerName() : action.uuid().toString();
        if (!safeName.equals(action.playerName())) {
            plugin.getLogger().warning(clre20.antiAFK.config.ConsoleText.t("unsafe-name", "uuid", action.uuid()));
        }
        for (String raw : action.profile().commands()) {
            String command = raw
                    .replace("%player%", safeName)
                    .replace("%uuid%", action.uuid().toString())
                    .replace("%region%", regionName)
                    .replace("%world%", action.world());
            try {
                Bukkit.dispatchCommand(console, command);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, clre20.antiAFK.config.ConsoleText.t("command-failed", "command", command), e);
            }
        }
        plugin.getLogger().info(clre20.antiAFK.config.ConsoleText.t("afk-action", "player", action.playerName(), "region", regionName,
                "world", action.world(), "profile", action.profile().name()));
    }

    private record PendingAction(String playerName, UUID uuid, Region region, String world,
                                 ConfigManager.ActionProfile profile) {
    }
}
