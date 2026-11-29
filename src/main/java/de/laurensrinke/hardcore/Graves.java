package de.laurensrinke.hardcore;

import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.Skull;
import org.bukkit.block.data.Rotatable;
import org.bukkit.entity.ArmorStand;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Builds a Grab at every death, keeps Kreuz and Player Head indestructible. Persisted under "graves" in data.yml. */
class Graves implements Listener {
    private final HardcorePlugin plugin;
    private final List<Grave> graves = new ArrayList<>();

    Graves(HardcorePlugin plugin) {
        this.plugin = plugin;
        plugin.data().getMapList("graves").forEach(m -> graves.add(Grave.fromMap(m)));
    }

    List<Grave> all() { return List.copyOf(graves); }

    /** The Grab whose Kreuz or Player Head is this block, or null. */
    Grave at(Block block) {
        return graves.stream().filter(g -> g.isProtected(block)).findFirst().orElse(null);
    }

    /** Forgets the Grab; its Lodestone goes with it (filled like the ground below), Kreuz and head are the caller's. */
    void remove(Grave grave) {
        Block lodestone = grave.lodestone();
        if (lodestone != null) lodestone.setType(lodestone.getRelative(BlockFace.DOWN).getType());
        graves.remove(grave);
        save();
    }

    private void save() {
        plugin.data().set("graves", graves.stream().map(Grave::toMap).toList());
        plugin.saveData();
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        var player = event.getPlayer();
        Block base = GraveSite.find(player.getLocation(), player.getFallDistance(), facing(player.getLocation().getYaw()));
        var world = base.getWorld();
        long day = world.getFullTime() / 24000 + 1;
        var nameTag = world.spawn(new Location(world, base.getX() + 0.5, base.getY() + 3, base.getZ() + 0.5), ArmorStand.class, stand -> {
            stand.setInvisible(true);
            stand.setSmall(true);
            stand.setGravity(false);
            stand.setInvulnerable(true);
            stand.setPersistent(true);
            stand.customName(Component.text(player.getName() + " – tot seit Tag " + day));
            stand.setCustomNameVisible(false); // vanilla shows the name only while the crosshair is on it
        });
        var grave = new Grave(player.getUniqueId(), player.getName(), world.getName(), base.getX(), base.getY(), base.getZ(),
                facing(player.getLocation().getYaw()), day, nameTag.getUniqueId());

        grave.cross().forEach(b -> b.setType(Material.OBSIDIAN));
        if (grave.lodestone() != null) grave.lodestone().setType(Material.LODESTONE); // target of the Grab-Kompass
        Block head = grave.head();
        head.setType(Material.PLAYER_HEAD);
        var skull = (Skull) head.getState();
        skull.setOwningPlayer(player);
        skull.update(); // before the rotation: update() writes the state's (default) block data back
        var rotation = (Rotatable) head.getBlockData();
        rotation.setRotation(grave.facing());
        head.setBlockData(rotation);

        var leftover = fillChest(grave, event.getDrops());
        event.getDrops().clear();
        event.getDrops().addAll(leftover); // only if more than 54 stacks: rather drop than delete
        event.setDroppedExp(0);

        graves.add(grave);
        save();
    }

    /** Cardinal direction of a yaw (0 = south, 90 = west). Not Entity.getFacing(): MockBukkit lacks it. */
    private static BlockFace facing(float yaw) {
        return List.of(BlockFace.SOUTH, BlockFace.WEST, BlockFace.NORTH, BlockFace.EAST).get(Math.round(yaw / 90) & 3);
    }

    private List<ItemStack> fillChest(Grave grave, List<ItemStack> items) {
        var halves = grave.chest();
        var types = List.of(org.bukkit.block.data.type.Chest.Type.LEFT, org.bukkit.block.data.type.Chest.Type.RIGHT);
        List<ItemStack> rest = items.stream().filter(it -> it != null && !it.isEmpty()).toList();
        for (int i = 0; i < 2; i++) {
            Block half = halves.get(i);
            half.setType(Material.CHEST);
            var data = (org.bukkit.block.data.type.Chest) half.getBlockData();
            data.setFacing(grave.facing());
            data.setType(types.get(i));
            half.setBlockData(data);
            var chest = (Chest) half.getState();
            // Each half's own 27 slots, so it does not matter whether the server already sees them as one Double Chest.
            // No update() afterwards: getBlockInventory() of a placed chest is the live one, update() would reset it.
            rest = new ArrayList<>(chest.getBlockInventory().addItem(rest.toArray(ItemStack[]::new)).values());
        }
        return rest;
    }

    private boolean isProtected(Block block) { return at(block) != null; }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (isProtected(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler
    public void onEntityExplode(EntityExplodeEvent event) { event.blockList().removeIf(this::isProtected); }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent event) { event.blockList().removeIf(this::isProtected); }

    @EventHandler
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (isProtected(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(this::isProtected)) event.setCancelled(true);
    }

    @EventHandler
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(this::isProtected)) event.setCancelled(true);
    }

    @EventHandler
    public void onBurn(BlockBurnEvent event) {
        if (isProtected(event.getBlock())) event.setCancelled(true);
    }

    /** The invisible name tag must not become an armour rack. */
    @EventHandler
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        if (graves.stream().anyMatch(g -> g.nameTag().equals(event.getRightClicked().getUniqueId()))) event.setCancelled(true);
    }
}
