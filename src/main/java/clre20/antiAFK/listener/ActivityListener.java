package clre20.antiAFK.listener;

import clre20.antiAFK.AntiAFK;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * 玩家上下線時建立、清除處置狀態與選取資料。活動記錄由 {@link clre20.antiAFK.afk.AfkTracker} 負責。
 */
public final class ActivityListener implements Listener {

    private final AntiAFK plugin;

    public ActivityListener(AntiAFK plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        plugin.getAfkManager().track(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        plugin.getAfkManager().untrack(event.getPlayer().getUniqueId());
        plugin.getSelectionManager().clear(event.getPlayer().getUniqueId());
    }
}
