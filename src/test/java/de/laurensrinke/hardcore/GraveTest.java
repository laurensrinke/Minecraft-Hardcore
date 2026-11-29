package de.laurensrinke.hardcore;

import net.kyori.adventure.text.Component;
import org.bukkit.ExplosionResult;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.Skull;
import org.bukkit.block.data.Rotatable;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class GraveTest {
    private ServerMock server;
    private HardcorePlugin plugin;
    private WorldMock world;
    private PlayerDeathEvent lastDeath;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(HardcorePlugin.class);
        world = new WorldMock(Material.STONE, -64, 320, 63); // ground up to y=63, so the death spot at y=64 is suitable
        world.setName("world_test");
        server.addWorld(world);
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler(priority = EventPriority.MONITOR)
            void onDeath(PlayerDeathEvent e) { lastDeath = e; }
        }, MockBukkit.createMockPlugin());
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    /** Player standing at (10, 64, 20) looking north dies there. */
    private PlayerMock dieAt(World w) {
        PlayerMock player = server.addPlayer();
        player.teleport(new Location(w, 10.5, 64, 20.5, 180, 0)); // yaw 180 = north
        player.setHealth(0);
        server.getScheduler().performOneTick();
        return player;
    }

    private Block at(World w, int x, int y, int z) { return w.getBlockAt(x, y, z); }

    private List<Block> crossAndHead(World w) {
        return List.of(at(w, 10, 64, 20), at(w, 10, 65, 20), at(w, 10, 66, 20),
                at(w, 9, 66, 20), at(w, 11, 66, 20), at(w, 10, 67, 20));
    }

    @ParameterizedTest
    @EnumSource(value = World.Environment.class, names = {"NORMAL", "NETHER", "THE_END"})
    void crossWithPlayerHeadStandsAtDeathSpotInEveryDimension(World.Environment env) {
        world.setEnvironment(env);
        PlayerMock player = dieAt(world);

        for (Block b : crossAndHead(world).subList(0, 5)) assertEquals(Material.OBSIDIAN, b.getType(), b.toString());
        Block head = at(world, 10, 67, 20);
        assertEquals(Material.PLAYER_HEAD, head.getType());
        assertEquals(player.getUniqueId(), ((Skull) head.getState()).getOwningPlayer().getUniqueId());
        assertEquals(BlockFace.NORTH, ((Rotatable) head.getBlockData()).getRotation());
        assertEquals(Material.CHEST, at(world, 10, 61, 20).getType());
        assertEquals(Material.CHEST, at(world, 11, 61, 20).getType());
    }

    @Test
    void nameTagShowsNameAndDeathDayAboveTheHeadFromNearby() {
        world.setFullTime(24000L * 4 + 100); // fifth in-game day
        PlayerMock player = dieAt(world);

        TextDisplay tag = world.getEntitiesByClass(TextDisplay.class).stream().findFirst().orElseThrow();
        assertEquals(Component.text(player.getName() + " – tot seit Tag 5"), tag.text());
        assertEquals(Display.Billboard.CENTER, tag.getBillboard(), "turns to whoever looks");
        assertTrue(tag.getViewRange() < 1, "readable only near the Grab, not across the map");
        assertEquals(at(world, 10, 68, 20), tag.getLocation().getBlock(), "just above the Player Head");
    }

    @Test
    void graveChestHoldsWholeInventoryAndNothingDrops() {
        PlayerMock player = server.addPlayer();
        player.teleport(new Location(world, 10.5, 64, 20.5, 180, 0));
        var inv = player.getInventory();
        // 36 different stacks, so nothing merges and every slot must end up in the chest
        var kinds = Arrays.stream(Material.values()).filter(m -> m.isItem() && !m.isAir() && !m.isLegacy()).limit(36).toList();
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(kinds.get(i)));
        inv.setHelmet(new ItemStack(Material.DIAMOND_HELMET));
        inv.setBoots(new ItemStack(Material.IRON_BOOTS));
        inv.setItemInOffHand(new ItemStack(Material.SHIELD));
        player.setLevel(30);

        player.setHealth(0);
        server.getScheduler().performOneTick();

        assertTrue(lastDeath.getDrops().isEmpty());
        assertEquals(0, lastDeath.getDroppedExp());
        List<ItemStack> inChest = Stream.of(at(world, 10, 61, 20), at(world, 11, 61, 20))
                .flatMap(b -> Arrays.stream(((Chest) b.getState()).getBlockInventory().getContents()))
                .filter(Objects::nonNull).toList();
        assertEquals(39, inChest.size());
        assertTrue(inChest.contains(new ItemStack(Material.DIAMOND_HELMET)));
        assertTrue(inChest.contains(new ItemStack(Material.IRON_BOOTS)));
        assertTrue(inChest.contains(new ItemStack(Material.SHIELD)));
        assertTrue(inChest.contains(new ItemStack(kinds.get(35))));
    }

    @Test
    void playersCannotBreakCrossOrHeadButMayBreakTheChest() {
        PlayerMock digger = server.addPlayer(); // joins first, so the death does not end the world
        dieAt(world);
        for (Block b : crossAndHead(world)) {
            Material before = b.getType();
            digger.simulateBlockBreak(b);
            assertEquals(before, b.getType(), b.toString());
        }

        digger.simulateBlockBreak(at(world, 10, 61, 20));
        assertEquals(Material.AIR, at(world, 10, 61, 20).getType());
    }

    @Test
    void explosionsSpareCrossAndHead() {
        dieAt(world);
        Block nearby = at(world, 12, 64, 20);
        var blocks = new ArrayList<>(crossAndHead(world));
        blocks.add(nearby);
        var entityBoom = new EntityExplodeEvent(server.addPlayer(), nearby.getLocation(), new ArrayList<>(blocks), 4, ExplosionResult.DESTROY);
        var blockBoom = new BlockExplodeEvent(nearby, nearby.getState(), new ArrayList<>(blocks), 4, ExplosionResult.DESTROY);

        server.getPluginManager().callEvent(entityBoom);
        server.getPluginManager().callEvent(blockBoom);

        assertEquals(List.of(nearby), entityBoom.blockList());
        assertEquals(List.of(nearby), blockBoom.blockList());
    }

    @Test
    void endermenPistonsAndFireCannotTouchCrossOrHead() {
        dieAt(world);
        for (Block b : crossAndHead(world)) {
            assertCancelled(new EntityChangeBlockEvent(server.addPlayer(), b, Material.AIR.createBlockData()));
            assertCancelled(new BlockPistonExtendEvent(at(world, 0, 64, 0), List.of(b), BlockFace.EAST));
            assertCancelled(new BlockPistonRetractEvent(at(world, 0, 64, 0), List.of(b), BlockFace.WEST));
            assertCancelled(new BlockBurnEvent(b, null));
        }
    }

    @Test
    void graveStaysProtectedAfterServerRestart() {
        PlayerMock digger = server.addPlayer(); // alive, so a broken head would really be broken
        dieAt(world);
        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);

        Block head = at(world, 10, 67, 20);
        digger.simulateBlockBreak(head);
        assertEquals(Material.PLAYER_HEAD, head.getType());
    }

    private void assertCancelled(Event event) {
        server.getPluginManager().callEvent(event);
        assertTrue(((org.bukkit.event.Cancellable) event).isCancelled(), event.getEventName());
    }
}
