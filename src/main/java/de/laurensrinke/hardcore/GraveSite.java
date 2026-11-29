package de.laurensrinke.hardcore;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.inventory.InventoryHolder;

import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Stream;

/** Ortsfindung: where a Grab stands when someone dies somewhere unsuitable (air, Lava, Void, water). */
final class GraveSite {
    private static final int RADIUS = 16;
    private static final Set<Material> NEVER_OVERWRITE = EnumSet.of(Material.BEDROCK, Material.NETHER_PORTAL,
            Material.END_PORTAL, Material.END_PORTAL_FRAME, Material.END_GATEWAY);

    private GraveSite() {}

    /** Kapelle and Friedhof must never be overwritten by a Grab. */
    static boolean inChapelArea(Block block) {
        Chapel chapel = plugin().chapel();
        return chapel != null && chapel.contains(block);
    }

    /** Neither another Grab nor anything with an inventory (its contents would be lost). */
    private static boolean taken(Block block) {
        return block.getState(false) instanceof InventoryHolder || plugin().graves().at(block) != null;
    }

    // By name, not JavaPlugin.getPlugin: MockBukkit loads the plugin through its own class loader.
    private static HardcorePlugin plugin() { return (HardcorePlugin) Bukkit.getPluginManager().getPlugin("Hardcore"); }

    /** The bottom Kreuz block for a Grab facing {@code facing}, near the death spot, same dimension. */
    static Block find(Location death, float fallDistance, BlockFace facing) {
        World w = death.getWorld();
        int x = death.getBlockX(), y = death.getBlockY(), z = death.getBlockZ();
        if (y < w.getMinHeight()) {
            // shortcut: the Void edge is guessed as death height + fall distance near the death column; track the last ground position if graves land far from edges.
            y += (int) fallDistance;
        } else {
            y = clamp(w, y);
            // fall through air and water: in the air the Grab goes to the ground below, in water to the bottom
            while (y - 1 >= w.getMinHeight() && passable(w.getBlockAt(x, y - 1, z))) y--;
        }
        y = clamp(w, y);
        if (fits(w, x, y, z, facing)) return w.getBlockAt(x, y, z); // the usual death on solid ground
        Block best = null;
        int bestDist = Integer.MAX_VALUE;
        for (int dx = -RADIUS; dx <= RADIUS; dx++)
            for (int dy = -RADIUS; dy <= RADIUS; dy++)
                for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                    int dist = dx * dx + dy * dy + dz * dz;
                    if (dist < bestDist && fits(w, x + dx, y + dy, z + dz, facing)) {
                        best = w.getBlockAt(x + dx, y + dy, z + dz);
                        bestDist = dist;
                    }
                }
        // shortcut: no ground within RADIUS (e.g. far out over the End void) -> the Grab floats at the spot; widen RADIUS if that happens.
        return best != null ? best : w.getBlockAt(x, y, z);
    }

    /** Keeps the whole Grab (Grabkiste 3 below, Player Head 3 above) inside the world. */
    private static int clamp(World w, int y) { return Math.max(w.getMinHeight() + 3, Math.min(w.getMaxHeight() - 4, y)); }

    private static boolean passable(Block b) { return !b.getType().isSolid() && b.getType() != Material.LAVA; }

    private static boolean fits(World w, int x, int y, int z, BlockFace facing) {
        if (y != clamp(w, y)) return false;
        Block base = w.getBlockAt(x, y, z);
        if (!base.getRelative(BlockFace.DOWN).getType().isSolid() || !passable(base) || !passable(base.getRelative(BlockFace.UP))) return false;
        var probe = new Grave(null, null, w.getName(), x, y, z, facing, 0, null);
        var above = Stream.concat(probe.cross().stream(), Stream.of(probe.head())).toList();
        var lodestone = probe.lodestone() == null ? Stream.<Block>empty() : Stream.of(probe.lodestone());
        return above.stream().noneMatch(b -> b.getType() == Material.LAVA)
                && Stream.of(above.stream(), probe.chest().stream(), lodestone).flatMap(s -> s)
                .noneMatch(b -> NEVER_OVERWRITE.contains(b.getType()) || inChapelArea(b) || taken(b));
    }
}
