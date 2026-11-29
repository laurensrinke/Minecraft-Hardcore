package de.laurensrinke.hardcore;

import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.entity.ItemFrame;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCursor;
import org.mockbukkit.mockbukkit.map.MapViewMock;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class SignpostTest {
    private ServerMock server;
    private HardcorePlugin plugin;
    private WorldMock world;

    /** MockBukkit's MapView lacks centre and tracking. */
    static class Map extends MapViewMock {
        int centerX, centerZ;

        Map(World world, int id) { super(world, id); }

        @Override public int getCenterX() { return centerX; }
        @Override public int getCenterZ() { return centerZ; }
        @Override public void setCenterX(int x) { centerX = x; }
        @Override public void setCenterZ(int z) { centerZ = z; }
        @Override public void setTrackingPosition(boolean b) {}
        @Override public void setUnlimitedTracking(boolean b) {}
    }

    /** Use for every test in which someone dies in an overworld that has a Kapelle. */
    static class MapServer extends ServerMock {
        private int maps;

        @Override
        public MapViewMock createMap(World world) { return new Map(world, maps++); }
    }

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock(new MapServer());
        server.addWorld(new ChapelTest.HalfForest()); // overworld with the Kapelle
        plugin = MockBukkit.load(HardcorePlugin.class);
        world = new WorldMock(Material.STONE, -64, 320, 63); // graves go here, at (10, 64, 20)
        world.setName("world_test");
        server.addWorld(world);
        server.addPlayer(); // stays alive, so no death ends the world
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private PlayerMock dieAt(int x) {
        PlayerMock player = server.addPlayer();
        player.teleport(new Location(world, x + 0.5, 64, 20.5, 180, 0));
        player.setHealth(0);
        server.getScheduler().performOneTick();
        return player;
    }

    private ItemFrame frameAt(Location slot) {
        return slot.getWorld().getNearbyEntities(BoundingBox.of(slot.getBlock()), e -> e instanceof ItemFrame)
                .stream().map(ItemFrame.class::cast).findFirst().orElse(null);
    }

    /** Wegweiser hanging at the altar, in slot order. */
    private List<ItemStack> signposts() {
        return plugin.chapel().frameSlots().stream().map(this::frameAt).filter(Objects::nonNull)
                .map(ItemFrame::getItem).filter(it -> !it.isEmpty()).toList();
    }

    @Test
    void overworldDeathHangsTreasureMapWithMarkedGraveAtTheAltar() {
        PlayerMock player = dieAt(10);

        var signposts = signposts();
        assertEquals(1, signposts.size());
        ItemStack map = signposts.getFirst();
        assertEquals(Material.FILLED_MAP, map.getType());
        assertEquals(Component.text("Grab von " + player.getName()), map.getItemMeta().customName());
        var view = ((MapMeta) map.getItemMeta()).getMapView();
        assertEquals(world, view.getWorld());
        assertEquals(10, view.getCenterX());
        assertEquals(20, view.getCenterZ());
        var redX = map.getData(DataComponentTypes.MAP_DECORATIONS).decorations().get("grave");
        assertEquals(List.of(MapCursor.Type.RED_X, 10.0, 20.0), List.of(redX.type(), redX.x(), redX.z()));
        assertEquals(Material.STONE, world.getBlockAt(10, 63, 20).getType(), "no lodestone in the overworld");
    }

    @ParameterizedTest
    @EnumSource(value = World.Environment.class, names = {"NETHER", "THE_END"})
    void netherAndEndDeathHangsGraveCompassOnHiddenLodestone(World.Environment env) {
        world.setEnvironment(env);
        PlayerMock player = dieAt(10);

        ItemStack compass = signposts().getFirst();
        assertEquals(Material.COMPASS, compass.getType());
        assertEquals(Component.text("Grab von " + player.getName()), compass.getItemMeta().customName());
        var meta = (CompassMeta) compass.getItemMeta();
        Block lodestone = world.getBlockAt(10, 63, 20);
        assertEquals(lodestone.getLocation(), meta.getLodestone());
        assertTrue(meta.isLodestoneTracked());
        assertEquals(Material.LODESTONE, lodestone.getType(), "right under the Kreuz");
    }

    @Test
    void lodestoneIsIndestructibleAndGoesWithTheCross() {
        world.setEnvironment(World.Environment.NETHER);
        dieAt(10);
        Block lodestone = world.getBlockAt(10, 63, 20);

        server.addPlayer().simulateBlockBreak(lodestone);
        assertEquals(Material.LODESTONE, lodestone.getType());

        PlayerMock reviver = server.getOnlinePlayers().stream().map(PlayerMock.class::cast)
                .filter(p -> !plugin.isDead(p.getUniqueId())).findFirst().orElseThrow();
        reviver.getInventory().setItemInMainHand(new ItemStack(Material.TOTEM_OF_UNDYING));
        server.getPluginManager().callEvent(new PlayerInteractEvent(reviver, Action.RIGHT_CLICK_BLOCK,
                reviver.getInventory().getItemInMainHand(), world.getBlockAt(10, 67, 20), BlockFace.UP, EquipmentSlot.HAND));
        assertEquals(Material.AIR, world.getBlockAt(10, 64, 20).getType(), "revived");
        assertNotEquals(Material.LODESTONE, lodestone.getType());
    }

    @Test
    void severalDeathsGetOneFrameEach() {
        PlayerMock a = dieAt(10), b = dieAt(40);

        var names = signposts().stream().map(it -> it.getItemMeta().customName()).toList();
        assertEquals(List.of(Component.text("Grab von " + a.getName()), Component.text("Grab von " + b.getName())), names);
    }

    @Test
    void takenSignpostIsNotReplaced() {
        dieAt(10);
        frameAt(plugin.chapel().frameSlots().getFirst()).setItem(null); // someone took it

        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);
        server.getScheduler().performOneTick();

        assertEquals(List.of(), signposts());
    }

    @Test
    void fullAltarHangsNoMoreSignposts() {
        int slots = plugin.chapel().frameSlots().size();
        for (int i = 0; i <= slots; i++) dieAt(10 + 30 * i);

        assertEquals(slots, signposts().size());
    }

    @Test
    void altarFramesSurviveExplosionsAndBreakingButTheWegweiserCanBeTaken() {
        dieAt(10);
        ItemFrame frame = frameAt(plugin.chapel().frameSlots().getFirst());
        PlayerMock player = server.addPlayer();

        assertCancelled(new HangingBreakEvent(frame, HangingBreakEvent.RemoveCause.EXPLOSION));
        assertCancelled(new HangingBreakByEntityEvent(frame, player,
                DamageSource.builder(DamageType.PLAYER_ATTACK).withDirectEntity(player).build(), HangingBreakEvent.RemoveCause.ENTITY));
        assertCancelled(new EntityDamageEvent(frame, EntityDamageEvent.DamageCause.BLOCK_EXPLOSION,
                DamageSource.builder(DamageType.EXPLOSION).build(), 4));
        var take = new EntityDamageByEntityEvent(player, frame, EntityDamageEvent.DamageCause.ENTITY_ATTACK,
                DamageSource.builder(DamageType.PLAYER_ATTACK).withDirectEntity(player).build(), 1);
        server.getPluginManager().callEvent(take);
        assertFalse(take.isCancelled(), "punching the frame drops the Wegweiser");
    }

    @Test
    void nothingCanBePutIntoAnEmptyAltarFrame() {
        dieAt(10);
        ItemFrame frame = frameAt(plugin.chapel().frameSlots().getFirst());
        frame.setItem(null); // the Wegweiser was taken
        PlayerMock player = server.addPlayer();
        player.getInventory().setItemInMainHand(new ItemStack(Material.DIRT));

        assertCancelled(new PlayerInteractEntityEvent(player, frame, EquipmentSlot.HAND));
    }

    private void assertCancelled(org.bukkit.event.Event event) {
        server.getPluginManager().callEvent(event);
        assertTrue(((org.bukkit.event.Cancellable) event).isCancelled(), event.getEventName());
    }
}
