package de.laurensrinke.hardcore;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.MapDecorations;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.Skull;
import org.bukkit.block.sign.Side;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.entity.ItemFrame;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCursor;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.LogRecord;

import static org.junit.jupiter.api.Assertions.*;

/** A world that still has the first chapel (data.yml without version) gets the current one at the next start. */
class ChapelRebuildTest {
    /** Where the old chapel stands: plains, far from the forest where the plugin would build a new one. */
    private static final Location OLD = new Location(null, 0, 64, 0);
    private static final int CROSSES = 25; // one more than the 24 plots inside the new wall

    private ServerMock server;
    private ChapelTest.HalfForest world;
    private HardcorePlugin plugin;
    private final List<String> log = new ArrayList<>();

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock(new SignpostTest.MapServer());
        world = new ChapelTest.HalfForest();
        server.addWorld(world);
        OLD.setWorld(world);
        plugin = MockBukkit.load(HardcorePlugin.class);
        plugin.getLogger().addHandler(new Handler() {
            @Override public void publish(LogRecord r) { log.add(r.getMessage()); }
            @Override public void flush() {}
            @Override public void close() {}
        });
        server.addPlayer().disconnect(); // a Lebender, so a death does not end the world
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private Block old(int x, int y, int z) { return OLD.getBlock().getRelative(x, y, z); }

    /** Plots of the first chapel: 3 rows of 4 at z 27, 30, 33 plus four added rows up to z 45. */
    private List<Location> oldPlots() {
        var plots = new ArrayList<Location>();
        for (int z = 27; z <= 45; z += 3) for (int x : new int[]{-8, -4, 4, 8}) plots.add(old(x, 1, z).getLocation().clone());
        return plots;
    }

    private List<Location> oldSlots() {
        var slots = new ArrayList<Location>();
        for (int y = 3; y <= 4; y++) for (int x = -3; x <= 3; x++) slots.add(old(x, y, 1).getLocation().clone());
        return slots;
    }

    private ItemStack treasureMap() {
        var item = new ItemStack(Material.FILLED_MAP);
        var view = Bukkit.createMap(world);
        view.setCenterX(300);
        view.setCenterZ(-40);
        item.editMeta(MapMeta.class, m -> { m.setMapView(view); m.customName(Component.text("Grab von Anna")); });
        return item;
    }

    private static final MapDecorations RED_X = MapDecorations.mapDecorations(Map.of("grave",
            MapDecorations.decorationEntry(MapCursor.Type.RED_X, 300, -40, 180)));

    private ItemStack graveCompass() {
        var item = new ItemStack(Material.COMPASS);
        item.editMeta(CompassMeta.class, m -> { m.setLodestone(new Location(world, 50, 10, 50)); m.setLodestoneTracked(true); });
        return item;
    }

    /** The first chapel as it stands in the world: a few of its blocks, Wegweiser in the frames, crosses on the Friedhof. */
    private void oldChapelWithData() {
        server.getPluginManager().disablePlugin(plugin);
        for (int y = 1; y <= 30; y += 29) for (int x : new int[]{-10, 10}) old(x, y, -1).setType(Material.DEEPSLATE_BRICKS);
        old(0, 28, 22).setType(Material.SOUL_LANTERN);
        var slots = oldSlots();
        hangFrame(slots.get(0), treasureMap());
        ItemFrame map = hangFrame(slots.get(0), null);
        map.getItem().setData(DataComponentTypes.MAP_DECORATIONS, RED_X); // MockBukkit's setItem drops it, its getItem is the live stack
        hangFrame(slots.get(1), null); // taken Wegweiser: empty frame
        hangFrame(slots.get(2), graveCompass());

        var plots = oldPlots();
        var entries = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < CROSSES; i++) {
            UUID id = UUID.randomUUID();
            String name = "Tote" + i;
            Block p = plots.get(i).getBlock();
            for (int y = 0; y <= 2; y++) p.getRelative(0, y, 0).setType(Material.OBSIDIAN);
            p.getRelative(-1, 2, 0).setType(Material.OBSIDIAN);
            p.getRelative(1, 2, 0).setType(Material.OBSIDIAN);
            p.getRelative(0, 3, 0).setType(Material.PLAYER_HEAD);
            var skull = (Skull) p.getRelative(0, 3, 0).getState();
            skull.setPlayerProfile(Bukkit.createProfile(id, name));
            skull.update();
            p.getRelative(BlockFace.SOUTH).setType(Material.DARK_OAK_SIGN);
            entries.add(Map.of("owner", id.toString(), "name", name, "x", p.getX(), "y", p.getY(), "z", p.getZ(), "died", i + 1, "revived", i + 2));
        }

        var data = plugin.data().createSection("chapel");
        data.set("world", world.getUID().toString());
        data.set("origin", OLD.toVector());
        data.set("frame-slots", slots.stream().map(Location::toVector).toList());
        data.set("frame-facing", "SOUTH");
        data.set("plots", plots.stream().map(Location::toVector).toList());
        data.set("cross-facing", "SOUTH");
        data.set("row-step", new Vector(0, 0, 3));
        plugin.data().set("cemetery", entries);
        plugin.saveData();
    }

    private ItemFrame hangFrame(Location slot, ItemStack item) {
        var frame = frameAt(slot);
        if (frame == null) frame = world.spawn(slot.toCenterLocation(), ItemFrame.class, f -> f.setFacingDirection(BlockFace.SOUTH, true));
        if (item != null) frame.setItem(item);
        return frame;
    }

    private ItemFrame frameAt(Location slot) {
        return world.getNearbyEntities(BoundingBox.of(slot.getBlock()), e -> e instanceof ItemFrame)
                .stream().map(ItemFrame.class::cast).findFirst().orElse(null);
    }

    private void restart() {
        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);
    }

    @Test
    void oldChapelIsRebuiltOnceAtItsOriginWithWegweiserAndCrossesMoved() {
        PlayerMock dying = server.addPlayer();
        dying.teleport(new Location(world, 300.5, 65, -39.5));
        dying.setHealth(0);
        server.getScheduler().performOneTick();
        var graves = plugin.graves().all();
        var revivals = plugin.data().get("revivals");
        oldChapelWithData();

        server.getPluginManager().enablePlugin(plugin);

        var chapel = plugin.chapel();
        assertEquals(OLD, chapel.origin(), "rebuilt where the old one stood");
        Block o = OLD.getBlock();
        assertEquals(Material.BELL, o.getRelative(0, 23, 22).getType(), "the new chapel");
        assertEquals(ChapelDesign.VERSION, plugin.data().getInt("chapel.version"));

        var slots = chapel.frameSlots();
        ItemStack map = frameAt(slots.get(0)).getItem();
        assertEquals(Material.FILLED_MAP, map.getType());
        assertEquals(300, ((MapMeta) map.getItemMeta()).getMapView().getCenterX());
        assertEquals(RED_X, map.getData(DataComponentTypes.MAP_DECORATIONS), "the Schatzkarte still shows the red X");
        assertTrue(frameAt(slots.get(1)) == null || frameAt(slots.get(1)).getItem().isEmpty(), "empty slot stays empty");
        ItemStack compass = frameAt(slots.get(2)).getItem();
        assertEquals(new Location(world, 50, 10, 50), ((CompassMeta) compass.getItemMeta()).getLodestone(), "the Grab-Kompass still has its Lodestone");
        for (int i = 3; i < slots.size(); i++) assertNull(frameAt(slots.get(i)), "slot " + i);
        for (Location s : oldSlots())
            if (!slots.contains(s)) assertNull(frameAt(s), "no old frame left at " + s);

        var entries = plugin.data().getMapList("cemetery");
        assertEquals(CROSSES, entries.size());
        var plots = chapel.plots();
        assertEquals(28, plots.size(), "a row was added for the 25th cross");
        for (int i = 0; i < CROSSES; i++) {
            Location plot = plots.get(i);
            var e = entries.get(i);
            assertEquals(List.of(plot.getBlockX(), plot.getBlockY(), plot.getBlockZ()), List.of(e.get("x"), e.get("y"), e.get("z")), "entry " + i);
            Block base = plot.getBlock();
            for (int y = 0; y <= 2; y++) assertEquals(Material.OBSIDIAN, base.getRelative(0, y, 0).getType(), "cross " + i);
            assertEquals(Material.OBSIDIAN, base.getRelative(-1, 2, 0).getType());
            assertEquals(Material.OBSIDIAN, base.getRelative(1, 2, 0).getType());
            var skull = (Skull) base.getRelative(0, 3, 0).getState();
            assertEquals("Tote" + i, skull.getPlayerProfile().getName());
            assertEquals(e.get("owner"), skull.getPlayerProfile().getId().toString());
            var sign = (Sign) base.getRelative(BlockFace.SOUTH).getState();
            var lines = sign.getSide(Side.FRONT).lines().stream().map(PlainTextComponentSerializer.plainText()::serialize).toList();
            assertEquals(List.of("Tote" + i, "Tod: Tag " + (i + 1), "Wiederbelebt:", "Tag " + (i + 2)), lines);
        }
        for (Location p : oldPlots()) {
            boolean partOfNewCross = plots.subList(0, CROSSES).stream().anyMatch(n -> n.getBlockZ() == p.getBlockZ() && Math.abs(n.getBlockX() - p.getBlockX()) <= 1);
            if (!partOfNewCross) assertNotEquals(Material.PLAYER_HEAD, p.getBlock().getRelative(0, 3, 0).getType(), "old cross gone at " + p);
        }

        assertEquals(graves, plugin.graves().all());
        assertEquals(revivals, plugin.data().get("revivals"));
        var grave = plugin.graves().all().getFirst();
        assertEquals(Material.OBSIDIAN, world.getBlockAt(grave.x(), grave.y(), grave.z()).getType(), "the Grab in the world stays");
        assertTrue(log.stream().anyMatch(l -> l.contains("Version 1 -> Version " + ChapelDesign.VERSION) && l.contains("0, 64, 0")
                && l.contains("2 Wegweiser") && l.contains(CROSSES + " Kreuze")), log.toString());

        o.getRelative(0, 23, 22).setType(Material.AIR);
        restart();
        assertEquals(Material.AIR, o.getRelative(0, 23, 22).getType(), "a second restart does not build again");
        assertEquals(OLD, plugin.chapel().origin());
    }

    /** The chapel of #14 (version 2, no Friedhofsmauer yet) with a Wegweiser and a cross gets the current design once. */
    @Test
    void chapelOfVersion2IsRebuiltOnceWithWegweiserAndCrossesMoved() {
        Location origin = plugin.chapel().origin();
        PlayerMock reviver = server.addPlayer(), revived = server.addPlayer(), dead = server.addPlayer();
        revived.teleport(origin.clone().add(.5, 1, -200.5));
        revived.setHealth(0);
        server.getScheduler().performOneTick();
        reviver.getInventory().setItemInMainHand(new ItemStack(Material.TOTEM_OF_UNDYING));
        server.getPluginManager().callEvent(new org.bukkit.event.player.PlayerInteractEvent(reviver, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK,
                reviver.getInventory().getItemInMainHand(), plugin.graves().all().getLast().head(), BlockFace.UP, org.bukkit.inventory.EquipmentSlot.HAND));
        dead.teleport(origin.clone().add(.5, 1, -300.5));
        dead.setHealth(0);
        server.getScheduler().performOneTick();
        List<Material> wegweiser = framesItems();
        long hanging = wegweiser.stream().filter(m -> m != Material.AIR).count();
        assertTrue(wegweiser.contains(Material.FILLED_MAP), "the Wegweiser of the dead hangs: " + wegweiser);
        Block altar = origin.getBlock().getRelative(0, 1, 3);
        altar.setType(Material.AIR); // shows whether it was rebuilt
        plugin.data().set("chapel.version", 2);
        plugin.saveData();

        restart();

        assertEquals(origin, plugin.chapel().origin(), "rebuilt where it stood");
        assertEquals(Material.CHISELED_STONE_BRICKS, altar.getType(), "rebuilt");
        assertEquals(ChapelDesign.VERSION, plugin.data().getInt("chapel.version"));
        assertEquals(wegweiser, framesItems(), "Wegweiser in the same slots");
        Location plot = plugin.chapel().plots().getFirst();
        var skull = (Skull) plot.getBlock().getRelative(0, 3, 0).getState();
        assertEquals(revived.getUniqueId(), skull.getPlayerProfile().getId(), "the cross moved along");
        assertEquals(1, plugin.data().getMapList("cemetery").size());
        assertTrue(log.stream().anyMatch(l -> l.contains("Version 2 -> Version " + ChapelDesign.VERSION) && l.contains("alter Ort")
                && l.contains(hanging + " Wegweiser") && l.contains("1 Kreuze")), log.toString());

        altar.setType(Material.AIR);
        restart();
        assertEquals(Material.AIR, altar.getType(), "a second restart does not build again");
    }

    private List<Material> framesItems() {
        return plugin.chapel().frameSlots().stream().map(this::frameAt).map(f -> f == null ? Material.AIR : f.getItem().getType()).toList();
    }

    /** Spec #13: a restart in the middle of the move finds the old version and moves again, so the version is saved last. */
    @Test
    void versionIsSavedOnlyAfterTheWegweiserHang() {
        oldChapelWithData();
        var versions = new ArrayList<String>();
        File file = new File(plugin.getDataFolder(), "data.yml");
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler void spawn(EntitySpawnEvent e) {
                if (e.getEntity() instanceof ItemFrame)
                    versions.add(plugin.data().get("chapel.version") + " / " + YamlConfiguration.loadConfiguration(file).get("chapel.version"));
            }
        }, MockBukkit.createMockPlugin()); // the Hardcore plugin is disabled until the start under test

        server.getPluginManager().enablePlugin(plugin);

        assertFalse(versions.isEmpty(), "Wegweiser were hung");
        assertTrue(versions.stream().allMatch(v -> v.equals("null / null")), "no version in memory / data.yml while hanging: " + versions);
        assertEquals(ChapelDesign.VERSION, YamlConfiguration.loadConfiguration(file).getInt("chapel.version"), "saved once done");
    }

    @Test
    void oldChapelMovesWhenTheNewOneDoesNotFitAndTheOldSiteIsCleared() {
        PlayerMock dying = server.addPlayer();
        dying.teleport(OLD.clone().add(12.5, 1, 10.5)); // inside the new build space, outside the old one
        dying.setHealth(0);
        server.getScheduler().performOneTick();
        var grave = plugin.graves().all().getFirst();
        oldChapelWithData();

        server.getPluginManager().enablePlugin(plugin);

        var chapel = plugin.chapel();
        assertNotEquals(OLD, chapel.origin(), "built elsewhere");
        assertEquals(Material.BELL, chapel.origin().getBlock().getRelative(0, 23, 22).getType());
        assertEquals(Material.FILLED_MAP, frameAt(chapel.frameSlots().getFirst()).getItem().getType(), "Wegweiser moved along");
        assertEquals(CROSSES, plugin.data().getMapList("cemetery").size());
        assertEquals(Material.PLAYER_HEAD, chapel.plots().get(CROSSES - 1).getBlock().getRelative(0, 3, 0).getType());
        assertEquals(Material.OBSIDIAN, world.getBlockAt(grave.x(), grave.y(), grave.z()).getType(), "the Grab stays");
        for (int x = -10; x <= 10; x++)
            for (int z = -1; z <= 38; z++) {
                assertTrue(old(x, 0, z).getType().isSolid(), "ground at " + x + ", " + z);
                for (int y = 1; y <= 31; y++)
                    assertEquals(Material.AIR, old(x, y, z).getType(), "old site cleared at " + x + ", " + y + ", " + z);
            }
        assertTrue(world.getNearbyEntities(new BoundingBox(-11, 60, -2, 11, 100, 40), e -> e instanceof ItemFrame).isEmpty(), "no old frames");
    }
}
