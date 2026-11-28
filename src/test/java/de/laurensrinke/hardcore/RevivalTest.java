package de.laurensrinke.hardcore;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ArmorStand;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import static org.junit.jupiter.api.Assertions.*;

class RevivalTest {
    private static final Location REVIVER_SPOT_XYZ = new Location(null, 13.5, 64, 22.5, 90, 0);

    private ServerMock server;
    private HardcorePlugin plugin;
    private WorldMock world;
    private PlayerMock reviver;
    private PlayerMock dead;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(HardcorePlugin.class);
        world = new WorldMock(Material.STONE, -64, 320, 63); // ground up to y=63, so the death spot at y=64 is suitable
        world.setName("world_test");
        server.addWorld(world);
        reviver = server.addPlayer(); // joins first, so the death does not end the world
        reviver.teleport(spot());
        dead = server.addPlayer();
        dead.teleport(new Location(world, 10.5, 64, 20.5, 180, 0));
        dead.getInventory().addItem(new ItemStack(Material.DIRT));
        dead.setHealth(0);
        server.getScheduler().performOneTick();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private Location spot() {
        var l = REVIVER_SPOT_XYZ.clone();
        l.setWorld(world);
        return l;
    }

    private Block head() { return world.getBlockAt(10, 67, 20); }

    private PlayerInteractEvent rightClick(Block block, EquipmentSlot hand) {
        var event = new PlayerInteractEvent(reviver, Action.RIGHT_CLICK_BLOCK, reviver.getInventory().getItem(hand), block, BlockFace.UP, hand);
        server.getPluginManager().callEvent(event);
        return event;
    }

    private PlayerMock logInDead() {
        var again = new PlayerMock(server, dead.getName(), dead.getUniqueId());
        server.addPlayer(again);
        return again;
    }

    private void assertRevivedAtSpot() {
        PlayerMock again = logInDead();
        assertTrue(again.isOnline());
        assertEquals(spot(), again.getLocation());
        assertEquals(again.getAttribute(Attribute.MAX_HEALTH).getValue(), again.getHealth());
        assertTrue(again.getInventory().isEmpty());
        assertEquals(GameMode.SURVIVAL, again.getGameMode());
    }

    @Test
    void totemInMainHandOnCrossRevives() {
        reviver.getInventory().setItemInMainHand(new ItemStack(Material.TOTEM_OF_UNDYING));

        assertTrue(rightClick(world.getBlockAt(9, 66, 20), EquipmentSlot.HAND).isCancelled());

        assertTrue(reviver.getInventory().getItemInMainHand().isEmpty());
        reviver.assertSoundHeard(Sound.ITEM_TOTEM_USE);
        assertRevivedAtSpot();
    }

    @Test
    void totemInOffHandOnPlayerHeadRevivesAndUsesOnlyOneTotem() {
        reviver.getInventory().setItemInOffHand(new ItemStack(Material.TOTEM_OF_UNDYING, 2));

        rightClick(head(), EquipmentSlot.HAND);
        rightClick(head(), EquipmentSlot.OFF_HAND); // the client sends one click per hand

        assertEquals(1, reviver.getInventory().getItemInOffHand().getAmount());
        assertRevivedAtSpot();
    }

    @Test
    void rightClickOnNameTagRevives() {
        reviver.getInventory().setItemInMainHand(new ItemStack(Material.TOTEM_OF_UNDYING));
        ArmorStand tag = world.getEntitiesByClass(ArmorStand.class).stream().findFirst().orElseThrow();

        server.getPluginManager().callEvent(new PlayerInteractAtEntityEvent(reviver, tag, new Vector(), EquipmentSlot.HAND));

        assertTrue(tag.isDead());
        assertRevivedAtSpot();
    }

    @Test
    void crossAndHeadVanishButChestStays() {
        reviver.getInventory().setItemInMainHand(new ItemStack(Material.TOTEM_OF_UNDYING));
        rightClick(head(), EquipmentSlot.HAND);

        for (int y = 64; y <= 67; y++) assertEquals(Material.AIR, world.getBlockAt(10, y, 20).getType());
        assertEquals(Material.AIR, world.getBlockAt(9, 66, 20).getType());
        assertEquals(Material.AIR, world.getBlockAt(11, 66, 20).getType());
        assertEquals(Material.CHEST, world.getBlockAt(10, 61, 20).getType());
        assertEquals(Material.CHEST, world.getBlockAt(11, 61, 20).getType());
        assertTrue(world.getEntitiesByClass(ArmorStand.class).isEmpty());
    }

    @Test
    void withoutTotemNothingHappens() {
        reviver.getInventory().setItemInMainHand(new ItemStack(Material.DIAMOND));
        rightClick(head(), EquipmentSlot.HAND);

        assertEquals(Material.PLAYER_HEAD, head().getType());
        assertEquals(Material.DIAMOND, reviver.getInventory().getItemInMainHand().getType());
        assertFalse(logInDead().isOnline());
    }

    @Test
    void noRevivalAfterWorldEnd() {
        reviver.getInventory().setItemInMainHand(new ItemStack(Material.TOTEM_OF_UNDYING));
        reviver.setHealth(0); // last Lebender dies: Weltende
        server.getScheduler().performOneTick();
        assertTrue(plugin.worldEnd().hasEnded());
        var watcher = new PlayerMock(server, reviver.getName(), reviver.getUniqueId());
        server.addPlayer(watcher);
        watcher.getInventory().setItemInMainHand(new ItemStack(Material.TOTEM_OF_UNDYING));

        server.getPluginManager().callEvent(new PlayerInteractEvent(watcher, Action.RIGHT_CLICK_BLOCK,
                watcher.getInventory().getItemInMainHand(), head(), BlockFace.UP, EquipmentSlot.HAND));

        assertEquals(Material.PLAYER_HEAD, head().getType());
        assertEquals(Material.TOTEM_OF_UNDYING, watcher.getInventory().getItemInMainHand().getType());
    }

    @Test
    void revivalSurvivesRestartWhenTheDeadJoinsLater() {
        reviver.getInventory().setItemInMainHand(new ItemStack(Material.TOTEM_OF_UNDYING));
        rightClick(head(), EquipmentSlot.HAND);
        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);

        assertRevivedAtSpot();
    }

    @Test
    void secondLoginIsNormalNotAgainAtRevivalSpot() {
        reviver.getInventory().setItemInMainHand(new ItemStack(Material.TOTEM_OF_UNDYING));
        rightClick(head(), EquipmentSlot.HAND);
        PlayerMock again = logInDead();
        Location elsewhere = new Location(world, 50, 70, 50);
        again.teleport(elsewhere);
        again.disconnect();

        PlayerMock third = new PlayerMock(server, dead.getName(), dead.getUniqueId());
        third.teleport(elsewhere); // MockBukkit has no player files: stand in for the saved position
        server.addPlayer(third);

        assertEquals(elsewhere, third.getLocation());
    }
}
