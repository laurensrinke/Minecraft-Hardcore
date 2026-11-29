package de.laurensrinke.hardcore;

import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// Not final: MockBukkit subclasses the plugin class when loading it.
public class HardcorePlugin extends JavaPlugin implements Listener {
    static final Component DEAD_MESSAGE = Component.text("Du bist tot. Warte auf Wiederbelebung.");

    /** Everything that must survive a restart lives in data.yml: loaded in onEnable, saved on every change. */
    private File dataFile;
    private YamlConfiguration data;
    /** UUIDs of Tote. Read by the async pre-login thread, hence concurrent. */
    private Set<UUID> dead;
    private WorldEnd worldEnd;
    private Graves graves;
    private Chapel chapel;
    private Cemetery cemetery;

    @Override
    public void onEnable() {
        dataFile = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        dead = ConcurrentHashMap.newKeySet();
        data.getStringList("dead").forEach(id -> dead.add(UUID.fromString(id)));
        getServer().getPluginManager().registerEvents(this, this);
        worldEnd = new WorldEnd(this);
        getServer().getPluginManager().registerEvents(worldEnd, this);
        graves = new Graves(this);
        getServer().getPluginManager().registerEvents(graves, this);
        getServer().getPluginManager().registerEvents(new Revivals(this), this);
        var protection = new ProtectedArea();
        getServer().getPluginManager().registerEvents(protection, this);
        cemetery = new Cemetery(this); // before the chapel: rebuilding it moves the crosses
        chapel = Chapel.loadOrBuild(this, protection);
        getServer().getPluginManager().registerEvents(new Signposts(this), this);
    }

    YamlConfiguration data() {
        return data;
    }

    boolean isDead(UUID id) {
        return dead.contains(id);
    }

    /** The Tote becomes a Lebender again (may log in). Saves data.yml. */
    void revive(UUID id) {
        dead.remove(id);
        saveData();
    }

    public WorldEnd worldEnd() {
        return worldEnd;
    }

    Graves graves() {
        return graves;
    }

    /** The overworld's Kapelle; null in tests without a world, or while no open ground for it was found (retried at the next start). */
    public Chapel chapel() {
        return chapel;
    }

    Cemetery cemetery() {
        return cemetery;
    }

    /** Writes data.yml. Callers set their own top-level key in {@link #data()} first. */
    void saveData() {
        data.set("dead", dead.stream().map(UUID::toString).sorted().toList());
        try {
            data.save(dataFile);
        } catch (IOException e) {
            throw new IllegalStateException(dataFile + " konnte nicht gespeichert werden", e);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        var player = event.getPlayer();
        dead.add(player.getUniqueId());
        saveData();
        // Kick one tick later: kicking inside the death event interrupts vanilla's death handling.
        getServer().getScheduler().runTask(this, () -> {
            if (worldEnd.hasEnded()) player.setGameMode(GameMode.SPECTATOR);
            else player.kick(DEAD_MESSAGE);
        });
    }

    @EventHandler
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (dead.contains(event.getUniqueId()) && !worldEnd.hasEnded()) {
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, DEAD_MESSAGE);
        }
    }
}
