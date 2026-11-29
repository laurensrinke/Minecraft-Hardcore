package de.laurensrinke.hardcore;

import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.*;

class DeadPlayerTest {
    private static final Component DEAD = Component.text("Du bist tot. Warte auf Wiederbelebung.");

    private ServerMock server;
    private HardcorePlugin plugin;
    /** What the client was shown when it got thrown out (kick or rejected login). */
    private Component disconnectMessage;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(HardcorePlugin.class);
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler(priority = EventPriority.MONITOR)
            // MockBukkit swaps the constructor arguments: the kick message lands in leaveMessage().
            void onKick(PlayerKickEvent e) { disconnectMessage = e.leaveMessage(); }

            @EventHandler(priority = EventPriority.MONITOR)
            void onPreLogin(AsyncPlayerPreLoginEvent e) {
                if (e.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) disconnectMessage = e.kickMessage();
            }
        }, MockBukkit.createMockPlugin());
        // An offline Lebender keeps the world alive, so these deaths are not the Weltende.
        server.addPlayer().disconnect();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private void die(PlayerMock player) {
        player.setHealth(0);
        server.getScheduler().performOneTick();
    }

    /** A new login of the same account. (PlayerMock.reconnect() refuses after a kick.) */
    private PlayerMock logIn(PlayerMock player) {
        var again = new PlayerMock(server, player.getName(), player.getUniqueId());
        server.addPlayer(again);
        return again;
    }

    @Test
    void newPlayerJoinsAliveInSurvivalAtWorldSpawnEvenIfOthersAreDead() {
        die(server.addPlayer());

        PlayerMock newcomer = server.addPlayer();

        assertTrue(newcomer.isOnline());
        assertEquals(GameMode.SURVIVAL, newcomer.getGameMode());
        assertEquals(server.getWorlds().getFirst().getSpawnLocation(), newcomer.getLocation());
    }

    @Test
    void playerWhoDiesIsDisconnectedWithDeadMessage() {
        PlayerMock player = server.addPlayer();
        die(player);
        assertFalse(player.isOnline());
        assertEquals(DEAD, disconnectMessage);
    }

    @Test
    void deadPlayerCannotLogInAgain() {
        PlayerMock player = server.addPlayer();
        die(player);
        disconnectMessage = null;

        PlayerMock again = logIn(player);

        assertFalse(again.isOnline());
        assertEquals(DEAD, disconnectMessage);
    }

    @Test
    void deadPlayerStaysDeadAfterServerRestart() {
        PlayerMock player = server.addPlayer();
        die(player);
        restartPlugin();
        disconnectMessage = null;

        PlayerMock again = logIn(player);

        assertFalse(again.isOnline());
        assertEquals(DEAD, disconnectMessage);
    }

    /** Same data folder, fresh onEnable: the plugin must reload its state from disk. */
    private void restartPlugin() {
        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);
    }
}
