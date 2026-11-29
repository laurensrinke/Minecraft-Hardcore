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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

    /** South wall at z=52 with the gate at x -4..4, side walls at x = +-17, north wall at z=-6. */
    @Test
    void crumblingCemeteryWallWithBrokenGateAndAPathToTheChapel() {
        Set<Integer> heights = new HashSet<>();
        Set<Material> stones = new HashSet<>();
        int lanterns = 0, collapsed = 0;
        for (int z = -5; z <= 51; z++)
            for (int x : new int[]{-17, 17}) {
                int h = 0;
                while (isMasonry(at(x, h + 1, z))) h++;
                heights.add(h);
                if (h <= 1) collapsed++;
                for (int y = 1; y <= h; y++) stones.add(at(x, y, z).getType());
                if (at(x, h + 1, z).getType() == Material.SOUL_LANTERN) lanterns++;
            }
        assertTrue(heights.size() >= 4, "different heights: " + heights);
        assertTrue(collapsed >= 3, "partly collapsed");
        assertTrue(stones.size() >= 8, "many kinds of stone: " + stones);
        assertTrue(stones.contains(Material.MOSSY_STONE_BRICKS), "moss: " + stones);
        assertTrue(lanterns >= 1, "soul lanterns on some pillars");
        int north = 0;
        for (int x = -16; x <= 16; x++) if (isMasonry(at(x, 1, -6))) north++;
        assertTrue(north >= 15, "north wall");
        int graveMarkers = 0;
        for (int x = -16; x <= 16; x++) for (int z = -5; z <= 51; z++) if (Math.abs(x) >= 13 && at(x, 1, z).getType().name().endsWith("_WALL")) graveMarkers++;
        assertTrue(graveMarkers >= 4, "old nameless grave markers inside the wall");

        for (int y = 1; y <= 8; y++) assertTrue(isMasonry(at(-4, y, 52)), "left half of the gate stands, y " + y);
        assertEquals(Material.CHISELED_STONE_BRICKS, at(0, 10, 52).getType(), "keystone");
        assertEquals(Material.SOUL_LANTERN, at(0, 7, 52).getType(), "soul lantern under the keystone");
        for (int y = 7; y <= 10; y++) assertEquals(Material.AIR, at(2, y, 52).getType(), "right half of the arch is gone, y " + y);
        int rubble = 0;
        for (int x = 1; x <= 5; x++) for (int z = 53; z <= 58; z++) if (at(x, 1, z).getType().isSolid()) rubble++;
        assertTrue(rubble >= 2, "the right half lies in the grass");

        var paving = Set.of(Material.DIRT_PATH, Material.COARSE_DIRT, Material.MOSSY_COBBLESTONE, Material.GRAVEL);
        Set<Material> seen = new HashSet<>();
        for (int z = 29; z <= 58; z++) { // from the steps in front of the portal
            assertTrue(paving.contains(at(0, 0, z).getType()), "path at z " + z + ": " + at(0, 0, z).getType());
            seen.add(at(0, 0, z).getType());
            assertFalse(at(0, 1, z).getType().isSolid(), "nothing in the way at z " + z);
        }
        assertEquals(paving, seen, "mixed paving");
    }

    @Test
    void overgrownTheSameWayOnEveryBuild() {
        Map<String, String> first = builtBlocks();
        var kinds = new HashSet<Material>();
        first.values().forEach(b -> kinds.add(Material.matchMaterial(b.replaceAll("\\[.*", ""))));
        for (Material m : List.of(Material.VINE, Material.MOSS_CARPET, Material.SHORT_GRASS, Material.FERN, Material.LEAF_LITTER,
                Material.FIREFLY_BUSH, Material.BROWN_MUSHROOM, Material.LILY_OF_THE_VALLEY))
            assertTrue(kinds.contains(m), m + " grows somewhere");
        assertTrue(kinds.contains(Material.AZALEA_LEAVES) || kinds.contains(Material.FLOWERING_AZALEA_LEAVES), "azalea leaves on wall tops");

        MockBukkit.unmock(); // a second server with a fresh world builds the same chapel
        setUp();

        assertEquals(first, builtBlocks());
    }

    /** Block data of the whole build space, relative to the origin. */
    private Map<String, String> builtBlocks() {
        Map<String, String> blocks = new HashMap<>();
        for (int x = ChapelDesign.MIN.x(); x <= ChapelDesign.MAX.x(); x++)
            for (int y = 0; y <= ChapelDesign.MAX.y(); y++)
                for (int z = ChapelDesign.MIN.z(); z <= ChapelDesign.MAX.z(); z++)
                    if (!at(x, y, z).isEmpty()) blocks.put(x + "," + y + "," + z, at(x, y, z).getBlockData().getAsString());
        return blocks;
    }

    private static boolean isMasonry(Block b) {
        String n = b.getType().name();
        return b.getType().isSolid() && !n.endsWith("_WALL") && !n.endsWith("LANTERN");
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
    void cemeteryHas24FreePlotsIn6RowsInsideTheWallLeftAndRightOfThePath() {
        var chapel = plugin.chapel();
        var plots = chapel.plots();
        Location o = chapel.origin();
        assertEquals(24, plots.size());
        assertEquals(6, plots.stream().map(Location::getBlockZ).distinct().count(), "6 rows");
        for (Location plot : plots) {
            assertTrue(plot.getBlockZ() > o.getBlockZ() + 28, "south of tower and portal: " + plot);
            assertTrue(plot.getBlockZ() + 1 < o.getBlockZ() + 52 && Math.abs(plot.getBlockX() - o.getBlockX()) + 1 < 17, "inside the wall: " + plot);
            assertTrue(Math.abs(plot.getBlockX() - o.getBlockX()) - 1 > 1, "beside the path: " + plot);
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
        assertEquals(24, plugin.chapel().plots().size());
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
    void wallGateAndPathAreProtectedLikeTheChapel() {
        PlayerMock player = server.addPlayer();
        Block gate = at(-4, 3, 52), keystone = at(0, 10, 52), path = at(0, 0, 57), wall = at(17, 1, 20);
        wall.setType(Material.STONE_BRICKS); // wherever the wall has collapsed: the spot is still protected
        var enderman = world.spawnEntity(gate.getLocation(), EntityType.ENDERMAN);
        for (Block b : List.of(gate, keystone, path, wall)) {
            Material type = b.getType();
            player.simulateBlockBreak(b);
            assertEquals(type, b.getType(), "not broken: " + b);
            assertCancelled(new EntityChangeBlockEvent(enderman, b, Material.AIR.createBlockData()));
            assertCancelled(new BlockPistonExtendEvent(b.getRelative(BlockFace.EAST, 2), List.of(b.getRelative(BlockFace.EAST)), BlockFace.WEST));
            assertCancelled(new BlockBurnEvent(b, null));
            assertCancelled(new BlockFromToEvent(b.getRelative(BlockFace.UP, 2), b.getRelative(BlockFace.UP)));
        }
        player.simulateBlockPlace(Material.DIRT, path.getRelative(BlockFace.UP).getLocation());
        assertNotEquals(Material.DIRT, path.getRelative(BlockFace.UP).getType(), "nothing placed on the path");
        var blocks = new ArrayList<>(List.of(gate, keystone, path, wall));
        call(new EntityExplodeEvent(world.spawnEntity(gate.getLocation(), EntityType.CREEPER), gate.getLocation(), blocks, 1, ExplosionResult.DESTROY));
        assertEquals(List.of(), blocks, "explosions leave them alone");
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
