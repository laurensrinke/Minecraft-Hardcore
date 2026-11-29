package de.laurensrinke.hardcore;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.Arrays;

/** Weltende: once no Lebender is left, everyone may only watch as Spectator. Persisted as data.yml key "worldEnded". */
public class WorldEnd implements Listener {
    static final Component FALLEN = Component.text("Die Welt ist gefallen");
    private static final String KEY = "worldEnded";

    private final HardcorePlugin plugin;
    /** Read by the async pre-login thread. */
    private volatile boolean ended;

    WorldEnd(HardcorePlugin plugin) {
        this.plugin = plugin;
        ended = plugin.data().getBoolean(KEY);
    }

    /** Revive (and anything else that brings a player back) must refuse when this is true. */
    public boolean hasEnded() {
        return ended;
    }

    // MONITOR: runs after HardcorePlugin has marked the dying player as dead.
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        if (ended) return;
        // Lebende include offline players: everyone who ever joined and is not dead.
        boolean anyoneAlive = Arrays.stream(Bukkit.getOfflinePlayers())
                .map(OfflinePlayer::getUniqueId)
                .anyMatch(id -> !plugin.isDead(id));
        if (anyoneAlive) return;
        ended = true;
        plugin.data().set(KEY, true);
        plugin.saveData();
        Bukkit.broadcast(FALLEN);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (ended) event.getPlayer().setGameMode(GameMode.SPECTATOR);
    }

    @EventHandler
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        if (ended && event.getNewGameMode() != GameMode.SPECTATOR) event.setCancelled(true);
    }
}
