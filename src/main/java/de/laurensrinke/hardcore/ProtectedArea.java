package de.laurensrinke.hardcore;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.List;

/**
 * Areas whose blocks nothing can destroy or change: not players (breaking, placing, buckets), explosions,
 * endermen and other mobs, pistons, fire or flowing lava/water. Only the plugin itself changes blocks there.
 * Item Frames there stay hanging and take no new items. The Kapelle registers its whole site, Friedhof included.
 */
public final class ProtectedArea implements Listener {
    private record Area(World world, BoundingBox box) {}

    private final List<Area> areas = new ArrayList<>();

    /**
     * box in block coordinates, max exclusive (a single block b is new BoundingBox(b.x, b.y, b.z, b.x + 1, b.y + 1, b.z + 1)).
     * The box is kept, not copied: growing it later grows the protected area.
     */
    public void protect(World world, BoundingBox box) {
        areas.add(new Area(world, box));
    }

    public boolean isProtected(Block block) {
        for (Area a : areas)
            if (a.world.equals(block.getWorld()) && a.box.contains(block.getX() + .5, block.getY() + .5, block.getZ() + .5)) return true;
        return false;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) { cancelIf(e, e.getBlock()); }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) { cancelIf(e, e.getBlock()); }

    /** The Friedhof signs keep their text. */
    @EventHandler(ignoreCancelled = true)
    public void onSignChange(SignChangeEvent e) { cancelIf(e, e.getBlock()); }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) { cancelIf(e, e.getBlock()); }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) { e.blockList().removeIf(this::isProtected); }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) { e.blockList().removeIf(this::isProtected); }

    /** Endermen, withers, ravagers, sheep eating grass, falling blocks landing, ... */
    @EventHandler(ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent e) { cancelIf(e, e.getBlock()); }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) { onPiston(e, e.getBlocks()); }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) { onPiston(e, e.getBlocks()); }

    /** Neither pull blocks out, push them in, nor let the piston head reach in. */
    private void onPiston(BlockPistonEvent e, List<Block> moved) {
        var touched = new ArrayList<Block>(moved);
        touched.add(e.getBlock().getRelative(e.getDirection()));
        for (Block b : moved) {
            touched.add(b.getRelative(e.getDirection()));
            touched.add(b.getRelative(e.getDirection().getOppositeFace()));
        }
        if (touched.stream().anyMatch(this::isProtected)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) { cancelIf(e, e.getBlock()); }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) { cancelIf(e, e.getBlock()); }

    @EventHandler(ignoreCancelled = true)
    public void onFireSpread(BlockSpreadEvent e) {
        if (e.getNewState().getType() == Material.FIRE) cancelIf(e, e.getBlock());
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) { cancelIf(e, e.getToBlock()); }

    /** Not broken by players, explosions, arrows or a missing wall. */
    @EventHandler(ignoreCancelled = true)
    public void onHangingBreak(HangingBreakEvent e) { cancelIf(e, e.getEntity().getLocation().getBlock()); }

    /** Only a player's hit may knock the Wegweiser out of a frame (that is how it is taken); explosions and arrows may not. */
    @EventHandler(ignoreCancelled = true)
    public void onFrameDamage(EntityDamageEvent e) {
        boolean byPlayer = e instanceof EntityDamageByEntityEvent d && d.getDamager() instanceof Player;
        if (e.getEntity() instanceof ItemFrame && !byPlayer) cancelIf(e, e.getEntity().getLocation().getBlock());
    }

    /** Nothing goes into an empty frame: the altar frames are for Wegweiser only. */
    @EventHandler(ignoreCancelled = true)
    public void onFrameInteract(PlayerInteractEntityEvent e) {
        if (e.getRightClicked() instanceof ItemFrame frame && frame.getItem().isEmpty()) cancelIf(e, frame.getLocation().getBlock());
    }

    private void cancelIf(Cancellable e, Block block) {
        if (isProtected(block)) e.setCancelled(true);
    }
}
