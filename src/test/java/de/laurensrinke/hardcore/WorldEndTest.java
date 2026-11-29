package de.laurensrinke.hardcore;

import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.*;

class WorldEndTest {
    private static final Component FALLEN = Component.text("Die Welt ist gefallen");

    private ServerMock server;
    private HardcorePlugin plugin;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(HardcorePlugin.class);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private void die(PlayerMock player) {
        player.setHealth(0);
        server.getScheduler().performOneTick();
    }

    private PlayerMock logIn(PlayerMock player) {
        var again = new PlayerMock(server, player.getName(), player.getUniqueId());
        server.addPlayer(again);
        return again;
    }

    private void restartPlugin() {
        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);
    }

    /** Two players, both die: the world has ended. Returns the one who died first. */
    private PlayerMock endWorld() {
        PlayerMock first = server.addPlayer();
        PlayerMock last = server.addPlayer();
        die(first);
        die(last);
        return first;
    }

    @Test
    void deathOfLastLivingEndsWorldAndTellsEveryoneOnline() {
        PlayerMock first = server.addPlayer();
        PlayerMock last = server.addPlayer();
        die(first);
        assertFalse(plugin.worldEnd().hasEnded());

        die(last);

        assertTrue(plugin.worldEnd().hasEnded());
        assertEquals(FALLEN, last.nextComponentMessage());
        assertTrue(last.isOnline());
        assertEquals(GameMode.SPECTATOR, last.getGameMode());
    }

    @Test
    void offlineLivingPlayerPreventsWorldEnd() {
        PlayerMock away = server.addPlayer();
        away.disconnect();
        PlayerMock other = server.addPlayer();

        die(other);

        assertFalse(plugin.worldEnd().hasEnded());
        assertFalse(other.isOnline());
        PlayerMock newcomer = server.addPlayer();
        assertEquals(GameMode.SURVIVAL, newcomer.getGameMode());
    }

    @Test
    void afterWorldEndDeadAndNewPlayersJoinAsSpectator() {
        PlayerMock dead = endWorld();

        PlayerMock again = logIn(dead);
        PlayerMock newcomer = server.addPlayer();

        assertTrue(again.isOnline());
        assertEquals(GameMode.SPECTATOR, again.getGameMode());
        assertEquals(GameMode.SPECTATOR, newcomer.getGameMode());
    }

    @Test
    void worldEndSurvivesRestart() {
        PlayerMock dead = endWorld();
        restartPlugin();

        assertTrue(plugin.worldEnd().hasEnded());
        PlayerMock again = logIn(dead);
        assertTrue(again.isOnline());
        assertEquals(GameMode.SPECTATOR, again.getGameMode());
    }

    @Test
    void noOneCanSwitchToSurvivalAfterWorldEnd() {
        endWorld();
        PlayerMock newcomer = server.addPlayer();

        newcomer.setGameMode(GameMode.SURVIVAL);

        assertEquals(GameMode.SPECTATOR, newcomer.getGameMode());
    }
}
