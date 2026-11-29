package de.laurensrinke.hardcore;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;


import static org.junit.jupiter.api.Assertions.*;

/** Ortsfindung: where the Grab ends up when the death spot is unsuitable. */
class GravePlacementTest {
    private ServerMock server;
    private HardcorePlugin plugin;
    private WorldMock world; // stone up to y=63, air above

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(HardcorePlugin.class);
        world = addWorld("ground", Material.STONE, 63);
        server.addPlayer().disconnect(); // a second Lebender, so the death does not end the world
    }

    @AfterEach
    void tearDown() { MockBukkit.unmock(); }

    private WorldMock addWorld(String name, Material ground, int groundHeight) {
        var w = new WorldMock(ground, -64, 320, groundHeight);
        w.setName(name);
        server.addWorld(w);
        return w;
    }

    /** Dies at (x, y, z) looking north; returns the bottom Obsidian of the new Kreuz. */
    private Block dieAt(World w, double x, double y, double z, float fallDistance) {
        PlayerMock player = server.addPlayer();
        player.teleport(new Location(w, x + 0.5, y, z + 0.5, 180, 0));
        player.setFallDistance(fallDistance);
        player.setHealth(0);
        var grave = plugin.graves().all().getLast();
        Block base = w.getBlockAt(grave.x(), grave.y(), grave.z());
        assertEquals(Material.OBSIDIAN, base.getType());
        assertEquals(Material.PLAYER_HEAD, grave.head().getType());
        return base;
    }

    private void fill(World w, int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) w.getBlockAt(x, y, z).setType(m);
    }

    @Test
    void deathOnGroundKeepsTheDeathSpot() {
        assertEquals(world.getBlockAt(10, 64, 20), dieAt(world, 10, 64, 20, 0));
    }

    @Test
    void deathInTheAirPutsGraveOnTheGroundBelow() {
        assertEquals(world.getBlockAt(10, 64, 20), dieAt(world, 10, 90.3, 20, 3));
    }

    @Test
    void deathInWaterPutsCrossOnTheBottom() {
        fill(world, 0, 50, 10, 20, 63, 30, Material.WATER); // lake, bottom at y=49
        assertEquals(world.getBlockAt(10, 50, 20), dieAt(world, 10, 61, 20, 0));
    }

    @Test
    void deathInLavaPutsGraveOnNearestGroundWithoutLava() {
        fill(world, 5, 58, 15, 15, 63, 25, Material.LAVA); // pool, shore at y=63 around it
        Block base = dieAt(world, 10, 62, 20, 0);
        assertEquals(64, base.getY());
        assertTrue(base.getRelative(0, -1, 0).getType().isSolid());
        assertTrue(Math.max(Math.abs(base.getX() - 10), Math.abs(base.getZ() - 20)) <= 7, base.toString());
        assertFalse(base.getX() >= 5 && base.getX() <= 15 && base.getZ() >= 15 && base.getZ() <= 25, "over the lava: " + base);
    }

    @ParameterizedTest
    @EnumSource(value = World.Environment.class, names = {"NORMAL", "NETHER", "THE_END"})
    void fallIntoVoidPutsGraveAtTheEdge(World.Environment env) {
        var voidWorld = addWorld("void", Material.AIR, -100); // nothing but the mock's bedrock layer at y=-64
        voidWorld.setEnvironment(env);
        fill(voidWorld, 0, 63, 15, 10, 63, 25, Material.STONE); // island, east edge at x=10
        // fell off the east edge at feet height 64, died 194 blocks lower, a few blocks further east
        assertEquals(voidWorld.getBlockAt(10, 64, 20), dieAt(voidWorld, 13, -130, 20, 194));
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"BEDROCK", "NETHER_PORTAL", "END_PORTAL_FRAME", "END_GATEWAY"})
    void graveNeverOverwritesBedrockOrPortals(Material keep) {
        world.getBlockAt(10, 61, 20).setType(keep); // where the Grabkiste would go
        world.getBlockAt(10, 66, 20).setType(keep); // where the Kreuz would go
        Block base = dieAt(world, 10, 64, 20, 0);
        assertNotEquals(world.getBlockAt(10, 64, 20), base);
        assertEquals(keep, world.getBlockAt(10, 61, 20).getType());
        assertEquals(keep, world.getBlockAt(10, 66, 20).getType());
    }

    @Test
    void graveNeverOverwritesAnotherGrave() {
        PlayerMock reviver = server.addPlayer();
        dieAt(world, 10, 64, 20, 0); // Kreuz arm at (11, 66, 20), Grabkiste at (10..11, 61, 20)
        Grave first = plugin.graves().all().getFirst();
        Block second = dieAt(world, 11, 64, 20, 0); // right next to it, Kreuz and Grabkiste would overlap the first

        assertNotEquals(world.getBlockAt(11, 64, 20), second);
        reviver.getInventory().setItemInMainHand(new ItemStack(Material.TOTEM_OF_UNDYING));
        server.getPluginManager().callEvent(new PlayerInteractEvent(reviver, Action.RIGHT_CLICK_BLOCK,
                reviver.getInventory().getItemInMainHand(), plugin.graves().all().getLast().head(), BlockFace.UP, EquipmentSlot.HAND));
        for (Block b : first.cross()) assertEquals(Material.OBSIDIAN, b.getType(), "first Kreuz still whole: " + b);
    }

    @Test
    void graveNeverOverwritesAChest() {
        Block buried = world.getBlockAt(10, 61, 20); // where the Grabkiste would go
        buried.setType(Material.CHEST);
        ((Chest) buried.getState()).getBlockInventory().addItem(new ItemStack(Material.DIAMOND, 7));

        Block base = dieAt(world, 10, 64, 20, 0);

        assertNotEquals(world.getBlockAt(10, 64, 20), base);
        assertTrue(((Chest) buried.getState()).getBlockInventory().contains(new ItemStack(Material.DIAMOND, 7)));
    }
}
