package de.laurensrinke.hardcore;

import org.bukkit.ExplosionResult;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.EntityType;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ChapelTest {
    /** Flat grass at y=64; forest only from x=600 east, plains elsewhere. */
    static class HalfForest extends WorldMock {
        HalfForest() { super(Material.GRASS_BLOCK, Biome.PLAINS, -64, 320, 64); }

        @Override
        public Biome getBiome(int x, int y, int z) { return x >= 600 ? Biome.FOREST : Biome.PLAINS; }

        @Override
        public Biome getBiome(Location l) { return getBiome(l.getBlockX(), l.getBlockY(), l.getBlockZ()); }
    }

    private ServerMock server;
    private WorldMock world;
    private HardcorePlugin plugin;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock(new SignpostTest.MapServer()); // deaths here hang a Schatzkarte
        world = new HalfForest();
        server.addWorld(world);
        plugin = MockBukkit.load(HardcorePlugin.class);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private Block at(int x, int y, int z) { return plugin.chapel().origin().getBlock().getRelative(x, y, z); }

    @Test
    void chapelStandsOnTheSurfaceOfAForestWithinRadiusOfSpawn() {
        Location origin = plugin.chapel().origin();
        Location spawn = world.getSpawnLocation();

        assertTrue(Math.hypot(origin.getX() - spawn.getX(), origin.getZ() - spawn.getZ()) <= 1000, origin.toString());
        assertTrue(origin.getX() >= 600, "in the forest: " + origin);
        assertEquals(64, origin.getBlockY(), "on the surface");
        assertEquals(Material.CHISELED_STONE_BRICKS, at(0, 1, 3).getType(), "altar");
        assertEquals(Material.BELL, at(0, 23, 22).getType(), "belfry of the west tower");
        assertEquals(Material.SOUL_LANTERN, at(0, 45, 22).getType(), "tip of the spire, about 45 blocks up");
        assertEquals(Material.POLISHED_DEEPSLATE, at(5, 4, 7).getType(), "pier between the windows");
        assertTrue(at(5, 5, 9).getType().name().endsWith("STAINED_GLASS"), "pointed window");
        assertEquals(Material.SOUL_LANTERN, at(8, 13, 7).getType(), "pinnacle on a flying buttress");
    }

    @Test
    void altarWallHasFreeSlotsForSeveralItemFrames() {
        var chapel = plugin.chapel();
        assertEquals(14, chapel.frameSlots().size());
        assertEquals(2, chapel.frameSlots().stream().map(Location::getBlockY).distinct().count(), "two rows of 7");
        assertEquals(BlockFace.SOUTH, chapel.frameFacing());
        for (Location slot : chapel.frameSlots()) {
            assertEquals(Material.AIR, slot.getBlock().getType());
            assertTrue(slot.getBlock().getRelative(chapel.frameFacing().getOppositeFace()).getType().isSolid(), "wall behind " + slot);
        }
    }

    @Test
    void cemeteryHasFreePlotsInRowsInFrontOfTheChapel() {
        var chapel = plugin.chapel();
        var plots = chapel.plots();
        assertTrue(plots.size() >= 12);
        assertTrue(plots.stream().map(Location::getBlockZ).distinct().count() >= 3, "several rows");
        for (Location plot : plots) {
            assertTrue(plot.getBlockZ() > chapel.origin().getBlockZ() + 28, "south of tower and portal: " + plot);
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = 0; dy <= 3; dy++)
                    assertEquals(Material.AIR, plot.getBlock().getRelative(dx, dy, 0).getType(), "room for a cross at " + plot);
            assertTrue(plot.getBlock().getRelative(BlockFace.DOWN).getType().isSolid());
            assertEquals(Material.AIR, plot.getBlock().getRelative(chapel.crossFacing()).getType(), "room for the sign");
        }
        assertEquals(chapel.rowStep().getBlockZ(), plots.get(4).getBlockZ() - plots.get(0).getBlockZ());
    }

    @Test
    void chapelDataStoresBuildVersionAndProtectedAreaWhichProtectsAfterARestart() {
        var data = plugin.data().getConfigurationSection("chapel");
        assertEquals(ChapelDesign.VERSION, data.getInt("version"));
        var area = (BoundingBox) data.get("area");
        assertTrue(area.contains(at(0, 45, 22).getLocation().toVector()), "the tower is in it");
        Block beyond = at(ChapelDesign.MAX.x() + 5, 1, 0);
        data.set("area", area.clone().expand(0, 0, 0, 10, 0, 0)); // as if the built chapel were wider
        plugin.saveData();

        restart();

        PlayerMock player = server.addPlayer();
        beyond.setType(Material.STONE);
        player.simulateBlockBreak(beyond);
        assertEquals(Material.STONE, beyond.getType(), "protected from the stored area, not the design's size");
    }

    private void restart() {
        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);
    }

    @Test
    void chapelIsBuiltOnlyOncePerWorldEvenAcrossRestarts() {
        Location origin = plugin.chapel().origin();
        at(0, 1, 3).setType(Material.AIR);

        restart();

        assertEquals(origin, plugin.chapel().origin());
        assertEquals(Material.AIR, at(0, 1, 3).getType(), "not rebuilt");
        assertEquals(12, plugin.chapel().plots().size());
    }

    @Test
    void playersCannotBreakOrPlaceBlocksInChapelOrCemetery() {
        PlayerMock player = server.addPlayer();
        Block wall = at(5, 4, 7), plotGround = plugin.chapel().plots().getFirst().getBlock().getRelative(BlockFace.DOWN);
        Material wallType = wall.getType(), groundType = plotGround.getType();

        player.simulateBlockBreak(wall);
        player.simulateBlockBreak(plotGround);
        player.simulateBlockPlace(Material.DIRT, plugin.chapel().plots().getFirst());

        assertEquals(wallType, wall.getType());
        assertEquals(groundType, plotGround.getType());
        assertEquals(Material.AIR, plugin.chapel().plots().getFirst().getBlock().getType());
    }

    @Test
    void playersCanStillBreakBlocksOutsideTheChapel() {
        PlayerMock player = server.addPlayer();
        Block outside = at(ChapelDesign.MAX.x() + 3, 0, 0);

        player.simulateBlockBreak(outside);

        assertEquals(Material.AIR, outside.getType());
    }

    @Test
    void explosionsLeaveChapelBlocksAlone() {
        Block wall = at(5, 4, 7), outside = at(ChapelDesign.MAX.x() + 3, 0, 0);
        var blocks = new ArrayList<>(List.of(wall, outside));

        call(new EntityExplodeEvent(world.spawnEntity(wall.getLocation(), EntityType.CREEPER), wall.getLocation(), blocks, 1, ExplosionResult.DESTROY));

        assertEquals(List.of(outside), blocks);
    }

    @Test
    void endermenPistonsFireAndLiquidsCannotChangeTheChapel() {
        Block pew = at(2, 1, 6), wall = at(5, 4, 7), outside = at(ChapelDesign.MAX.x() + 3, 1, 0);
        var enderman = world.spawnEntity(pew.getLocation(), EntityType.ENDERMAN);

        assertCancelled(new EntityChangeBlockEvent(enderman, pew, Material.AIR.createBlockData()));
        assertCancelled(new BlockPistonExtendEvent(wall.getRelative(BlockFace.EAST, 2), List.of(wall.getRelative(BlockFace.EAST)), BlockFace.WEST));
        assertCancelled(new BlockPistonRetractEvent(wall.getRelative(BlockFace.EAST, 2), List.of(wall), BlockFace.EAST));
        assertCancelled(new BlockBurnEvent(pew, null));
        assertCancelled(new BlockIgniteEvent(pew.getRelative(BlockFace.UP), BlockIgniteEvent.IgniteCause.SPREAD, (Block) null));
        assertCancelled(new BlockFromToEvent(outside.getRelative(BlockFace.WEST, 2), outside.getRelative(BlockFace.WEST, 3)));

        var outsideEvent = new BlockBurnEvent(outside, null);
        call(outsideEvent);
        assertFalse(outsideEvent.isCancelled(), "outside is not protected");
    }

    @Test
    void graveOfSomeoneDyingInTheCemeteryLandsOutsideChapelAndCemetery() {
        server.addPlayer().disconnect(); // a second Lebender, so the death does not end the world
        PlayerMock player = server.addPlayer();
        Location plot = plugin.chapel().plots().getFirst();
        player.teleport(plot.clone().add(.5, 0, .5));
        Map<Location, Material> before = chapelAndCemeteryBlocks();

        player.setHealth(0);

        var grave = plugin.graves().all().getLast();
        assertEquals(Material.OBSIDIAN, world.getBlockAt(grave.x(), grave.y(), grave.z()).getType(), "the Grab stands");
        assertEquals(before, chapelAndCemeteryBlocks(), "but not in chapel or cemetery");
    }

    /** Every block of the built site, from the foundation up, plus the ground below. */
    private Map<Location, Material> chapelAndCemeteryBlocks() {
        Map<Location, Material> blocks = new HashMap<>();
        for (int x = ChapelDesign.MIN.x(); x <= ChapelDesign.MAX.x(); x++)
            for (int y = -4; y <= ChapelDesign.MAX.y(); y++)
                for (int z = ChapelDesign.MIN.z(); z <= ChapelDesign.MAX.z(); z++) {
                    Block b = at(x, y, z);
                    blocks.put(b.getLocation().clone(), b.getType());
                }
        return blocks;
    }

    private void assertCancelled(Event event) {
        call(event);
        assertTrue(((Cancellable) event).isCancelled(), event.getEventName());
    }

    private void call(Event event) { server.getPluginManager().callEvent(event); }
}
