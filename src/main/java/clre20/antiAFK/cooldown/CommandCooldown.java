package clre20.antiAFK.cooldown;

import clre20.antiAFK.AntiAFK;
import clre20.antiAFK.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 指令冷卻：config.yml 的 command-cooldown.commands 列出的指令，用過後要等指定秒數才能再用。
 * <p>
 * 比對時會去掉 essentials: 這類前綴，並對應同一個指令的別名（例如設定 home，打 /ehome 也算）。
 * 冷卻會隨連續使用加長：上次冷卻結束後 grace 秒內又用，下次冷卻 × multiplier（最多 max 秒）；
 * 停用超過「冷卻＋grace」就恢復成基本秒數，偶爾使用的玩家永遠只有基本冷卻。被擋下的嘗試不會加長冷卻。
 * 在 HIGHEST 階段檢查（其他插件改寫過指令內容之後、指令執行之前）並擋下；
 * 指令真的送出（沒被任何插件取消）後才開始計時。
 * 冷卻資料只存 UUID、到期時間與目前冷卻長度，離線不清除（避免重登洗掉冷卻），每分鐘清掉已恢復的項目。
 */
public final class CommandCooldown implements Listener {

    public static final String BYPASS_PERMISSION = "antiafk.cooldown.bypass";
    private static final int MAX_LABEL_LENGTH = 64;
    private static final int MAX_CACHE = 1024;
    /** 快取中代表「不需要冷卻」的值 */
    private static final String NONE = "";

    /** 單一指令的冷卻狀態 */
    private static final class Entry {
        /** 冷卻結束時間 */
        long end;
        /** 這次的冷卻長度（毫秒） */
        long cooldownMs;
    }

    private final AntiAFK plugin;
    /** 玩家 → 設定的指令名稱 → 冷卻狀態（只在主執行緒使用） */
    private final Map<UUID, Map<String, Entry>> until = new HashMap<>();
    /** 玩家輸入的指令名稱 → 設定的指令名稱；只快取伺服器上存在的指令，數量有上限 */
    private final Map<String, String> labelCache = new HashMap<>();
    private BukkitTask pruneTask;

    public CommandCooldown(AntiAFK plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (pruneTask != null) {
            pruneTask.cancel();
        }
        pruneTask = Bukkit.getScheduler().runTaskTimer(plugin, this::prune, 1200L, 1200L);
    }

    /** 重載設定後呼叫：指令清單可能改了。 */
    public void onReload() {
        labelCache.clear();
    }

    public void stop() {
        if (pruneTask != null) {
            pruneTask.cancel();
            pruneTask = null;
        }
        until.clear();
        labelCache.clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Map<String, Integer> cooldowns = plugin.getConfigManager().getCommandCooldowns();
        if (cooldowns.isEmpty()) {
            return;
        }
        String key = resolve(event.getMessage(), cooldowns);
        if (key == null) {
            return;
        }
        Player player = event.getPlayer();
        if (player.hasPermission(BYPASS_PERMISSION)) {
            return;
        }
        Map<String, Entry> map = until.get(player.getUniqueId());
        Entry entry = map == null ? null : map.get(key);
        long now = System.currentTimeMillis();
        if (entry != null && entry.end > now) {
            event.setCancelled(true);
            long seconds = (entry.end - now + 999L) / 1000L;
            plugin.getMessageManager().send(player, "cooldown.blocked",
                    "command", key, "seconds", String.valueOf(seconds));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommandSent(PlayerCommandPreprocessEvent event) {
        Map<String, Integer> cooldowns = plugin.getConfigManager().getCommandCooldowns();
        if (cooldowns.isEmpty()) {
            return;
        }
        String key = resolve(event.getMessage(), cooldowns);
        if (key == null) {
            return;
        }
        Player player = event.getPlayer();
        if (player.hasPermission(BYPASS_PERMISSION)) {
            return;
        }
        ConfigManager cfg = plugin.getConfigManager();
        long now = System.currentTimeMillis();
        long baseMs = cooldowns.get(key) * 1000L;
        Entry entry = until.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>(4))
                .computeIfAbsent(key, k -> new Entry());
        long cooldownMs;
        if (entry.cooldownMs == 0L || now > entry.end + cfg.getCooldownGraceMs()) {
            // 第一次用，或停用夠久了：回到基本冷卻
            cooldownMs = baseMs;
        } else {
            long max = Math.max(baseMs, cfg.getCooldownMaxMs());
            cooldownMs = (long) Math.min(max, Math.max(baseMs, entry.cooldownMs * cfg.getCooldownMultiplier()));
        }
        entry.cooldownMs = cooldownMs;
        // 實際等待時間再隨機浮動，巨集抓不到確切秒數（加長的基準仍用未浮動的值）
        double jitter = cfg.getCooldownJitter();
        long actualMs = jitter <= 0 ? cooldownMs
                : Math.max(1000L, Math.round(cooldownMs * (1 + java.util.concurrent.ThreadLocalRandom.current().nextDouble(-jitter, jitter))));
        entry.end = now + actualMs;
        if (cooldownMs > baseMs) {
            plugin.getMessageManager().send(player, "cooldown.escalated",
                    "command", key, "seconds", String.valueOf((actualMs + 999L) / 1000L));
        }
    }

    /** 找出這條指令對應到設定裡的哪一個指令；不需要冷卻時回傳 null。 */
    private String resolve(String message, Map<String, Integer> cooldowns) {
        if (message.length() < 2 || message.charAt(0) != '/') {
            return null;
        }
        // 去掉 / 後面多打的空白
        int begin = 1;
        while (begin < message.length() && message.charAt(begin) == ' ') {
            begin++;
        }
        int space = message.indexOf(' ', begin);
        String label = (space < 0 ? message.substring(begin) : message.substring(begin, space)).toLowerCase(Locale.ROOT);
        if (label.isEmpty() || label.length() > MAX_LABEL_LENGTH) {
            return null;
        }
        String cached = labelCache.get(label);
        if (cached != null) {
            return cached.isEmpty() ? null : cached;
        }

        String found = null;
        String bare = label.substring(label.lastIndexOf(':') + 1);
        if (cooldowns.containsKey(label)) {
            found = label;
        } else if (cooldowns.containsKey(bare)) {
            found = bare;
        }
        Command command = Bukkit.getCommandMap().getCommand(label);
        if (found == null && command != null) {
            String name = command.getName().toLowerCase(Locale.ROOT);
            if (cooldowns.containsKey(name)) {
                found = name;
            } else {
                for (String alias : command.getAliases()) {
                    String a = alias.toLowerCase(Locale.ROOT);
                    if (cooldowns.containsKey(a)) {
                        found = a;
                        break;
                    }
                }
            }
        }
        // 不存在的指令不快取，避免玩家亂打把快取撐大
        if (command != null && labelCache.size() < MAX_CACHE) {
            labelCache.put(label, found == null ? NONE : found);
        }
        return found;
    }

    private void prune() {
        long now = System.currentTimeMillis();
        long grace = plugin.getConfigManager().getCooldownGraceMs();
        Iterator<Map<String, Entry>> it = until.values().iterator();
        while (it.hasNext()) {
            Map<String, Entry> map = it.next();
            map.values().removeIf(e -> now > e.end + grace);
            if (map.isEmpty()) {
                it.remove();
            }
        }
    }
}
