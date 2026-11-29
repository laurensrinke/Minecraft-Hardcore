package de.laurensrinke.hardcore;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.Skull;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.sign.Side;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CemeteryTest {
    private ServerMock server;
    private ChapelTest.HalfForest world;
    private HardcorePlugin plugin;
    private PlayerMock reviver;
    private UUID deadId;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock(new SignpostTest.MapServer()); // deaths here hang a Schatzkarte
        world = new ChapelTest.HalfForest();
        server.addWorld(world);
        plugin = MockBukkit.load(HardcorePlugin.class);
        reviver = server.addPlayer(); // stays alive, so no death ends the world
        var dead = new PlayerMock(server, "Toter", UUID.randomUUID());
        server.addPlayer(dead);
        deadId = dead.getUniqueId();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    /** The dead player logs in again (if revived before), dies far from the chapel and is revived at once. */
    private void dieAndBeRevived() {
        die(deadId, plugin.chapel().origin().clone().add(.5, 1, -200.5));
        reviver.getInventory().setItemInMainHand(new ItemStack(Material.TOTEM_OF_UNDYING));
        server.getPluginManager().callEvent(new PlayerInteractEvent(reviver, Action.RIGHT_CLICK_BLOCK,
                reviver.getInventory().getItemInMainHand(), plugin.graves().all().getLast().head(), BlockFace.UP, EquipmentSlot.HAND));
    }

    private void die(UUID id, Location where) {
        PlayerMock p = server.getPlayer(id) != null ? (PlayerMock) server.getPlayer(id) : new PlayerMock(server, "Toter", id);
        if (!p.isOnline()) server.addPlayer(p);
        p.teleport(where);
        p.setHealth(0);
        server.getScheduler().performOneTick();
    }

    private static String text(Component c) { return PlainTextComponentSerializer.plainText().serialize(c); }

    private static void assertCrossAt(Location plot) {
        Block base = plot.getBlock();
        for (int y = 0; y <= 2; y++) assertEquals(Material.OBSIDIAN, base.getRelative(0, y, 0).getType(), "cross at " + plot);
        assertEquals(Material.OBSIDIAN, base.getRelative(-1, 2, 0).getType());
        assertEquals(Material.OBSIDIAN, base.getRelative(1, 2, 0).getType());
        assertEquals(Material.PLAYER_HEAD, base.getRelative(0, 3, 0).getType());
    }

    @Test
    void revivedCrossMovesToFirstFreePlotWithSignInFront() {
        world.setFullTime(24000 * 4 + 100); // day 5
        dieAndBeRevived(); // died and revived on day 5
        Location plot = plugin.chapel().plots().getFirst();

        assertCrossAt(plot);
        Block head = plot.getBlock().getRelative(0, 3, 0);
        assertEquals(deadId, ((Skull) head.getState()).getOwningPlayer().getUniqueId());
        assertEquals(BlockFace.SOUTH, ((Rotatable) head.getBlockData()).getRotation());

        Block signBlock = plot.getBlock().getRelative(BlockFace.SOUTH);
        var sign = (Sign) signBlock.getState();
        var lines = sign.getSide(Side.FRONT).lines().stream().map(CemeteryTest::text).toList();
        assertEquals(List.of("Toter", "Tod: Tag 5", "Wiederbelebt:", "Tag 5"), lines);
        assertEquals(BlockFace.SOUTH, ((Rotatable) signBlock.getBlockData()).getRotation());
        var edit = new SignChangeEvent(signBlock, reviver, List.of(Component.text("weg")), Side.FRONT);
        server.getPluginManager().callEvent(edit);
        assertTrue(edit.isCancelled(), "players cannot edit the text");
    }

    @Test
    void everyDeathGetsItsOwnCrossAlsoAcrossRestarts() {
        dieAndBeRevived();
        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);
        dieAndBeRevived();

        assertCrossAt(plugin.chapel().plots().get(0));
        assertCrossAt(plugin.chapel().plots().get(1));
    }

    @Test
    void the25thCrossLiesInANewRowSouthOfTheWallBesideThePathAndIsProtectedAtOnce() {
        Location o = plugin.chapel().origin();
        for (int i = 0; i < 25; i++) dieAndBeRevived();

        var plots = plugin.chapel().plots();
        Location plot = plots.get(24);
        assertCrossAt(plot);
        assertTrue(plot.getBlockZ() > o.getBlockZ() + 52, "south of the wall: " + plot);
        assertTrue(plots.subList(0, 24).stream().allMatch(p -> p.getBlockZ() < plot.getBlockZ()), "a new row");
        assertTrue(Math.abs(plot.getBlockX() - o.getBlockX()) - 1 > 1, "not on the path: " + plot);

        reviver.simulateBlockBreak(plot.getBlock().getRelative(0, 2, 0));
        reviver.simulateBlockBreak(plot.getBlock().getRelative(BlockFace.SOUTH));
        assertCrossAt(plot);
        assertEquals(Material.DARK_OAK_SIGN, plot.getBlock().getRelative(BlockFace.SOUTH).getType());
    }

    @Test
    void fullCemeteryGrowsByARowWithoutTouchingChapelTreesOrGraves() {
        var chapel = plugin.chapel();
        Map<Location, Material> chapelBlocks = new HashMap<>();
        Block o = chapel.origin().getBlock();
        for (int x = ChapelDesign.MIN.x(); x <= ChapelDesign.MAX.x(); x++)
            for (int y = -1; y <= ChapelDesign.MAX.y(); y++)
                for (int z = ChapelDesign.MIN.z(); z <= ChapelDesign.MAX.z(); z++) {
                    Block b = o.getRelative(x, y, z);
                    chapelBlocks.put(b.getLocation().clone(), b.getType());
                }
        Location last = chapel.plots().getLast();
        Location firstOfLastRow = chapel.plots().get(chapel.plots().size() - ChapelDesign.PLOT_X.length);
        Location blockedRow = firstOfLastRow.clone().add(chapel.rowStep());
        int designRows = 0; // rows south of the wall that are still in the build space: kept free by the design
        for (; blockedRow.getZ() < chapel.area().getMaxZ() + 1; designRows++) blockedRow.add(chapel.rowStep());
        // beyond them a grave sits where the next row would go
        Location treeRow = blockedRow.clone().add(chapel.rowStep());
        Block tree = treeRow.getBlock().getRelative(0, 1, 0); // in the way of a cross in the row after
        tree.setType(Material.OAK_LOG);
        Location freeRow = treeRow.clone().add(chapel.rowStep());
        Block terrain = freeRow.getBlock().getRelative(1, 0, 0); // next to a cross: not needed
        terrain.setType(Material.STONE);
        freeRow.getBlock().setType(Material.SHORT_GRASS); // plants may go
        UUID other = server.addPlayer().getUniqueId();
        die(other, blockedRow.clone().add(.5, 0, .5));
        Grave grave = plugin.graves().all().getLast();
        int plotsBefore = chapel.plots().size() + designRows * ChapelDesign.PLOT_X.length;

        for (int i = 0; i <= plotsBefore; i++) dieAndBeRevived();

        assertEquals(plotsBefore + ChapelDesign.PLOT_X.length, chapel.plots().size(), "one new row after the free ones");
        Location newPlot = chapel.plots().get(plotsBefore);
        assertEquals(freeRow, newPlot, "skips the row the grave is in and the one the tree is in");
        assertEquals(Material.OAK_LOG, tree.getType(), "tree untouched");
        assertCrossAt(newPlot);
        assertEquals(Material.STONE, terrain.getType(), "terrain next to the cross stays");
        assertEquals(Material.OBSIDIAN, world.getBlockAt(grave.x(), grave.y(), grave.z()).getType(), "grave untouched");
        for (var e : chapelBlocks.entrySet()) {
            if (chapel.plots().stream().anyMatch(p -> isCrossOrSign(p, e.getKey()))) continue;
            assertEquals(e.getValue(), e.getKey().getBlock().getType(), "chapel block at " + e.getKey());
        }
        assertCrossAt(last);

        reviver.simulateBlockBreak(newPlot.getBlock());
        reviver.simulateBlockBreak(newPlot.getBlock().getRelative(BlockFace.SOUTH));
        assertCrossAt(newPlot);
        assertEquals(Material.DARK_OAK_SIGN, newPlot.getBlock().getRelative(BlockFace.SOUTH).getType());
    }

    private static boolean isCrossOrSign(Location plot, Location l) {
        int dx = l.getBlockX() - plot.getBlockX(), dy = l.getBlockY() - plot.getBlockY(), dz = l.getBlockZ() - plot.getBlockZ();
        return dz == 0 && dx == 0 && dy >= 0 && dy <= 3 || dz == 0 && dy == 2 && Math.abs(dx) == 1 || dz == 1 && dx == 0 && dy == 0;
    }
}
