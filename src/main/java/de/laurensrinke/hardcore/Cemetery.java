package de.laurensrinke.hardcore;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.Skull;
import org.bukkit.block.sign.Side;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Friedhof fills up: after a Wiederbelebung the Kreuz moves to the next free plot of the {@link Chapel}, with a sign
 * in front. One entry per death in data.yml, key "cemetery": [{owner, name, x, y, z, died, revived}], x/y/z = the plot.
 * When all plots are taken the Chapel adds a new row. The crosses are protected as part of the chapel area.
 */
class Cemetery {
    private static final String KEY = "cemetery";
    private final HardcorePlugin plugin;

    Cemetery(HardcorePlugin plugin) {
        this.plugin = plugin;
    }

    /** Builds the Grab's Kreuz on the next free plot. Call before the old Kreuz is removed: copies its Player Head. */
    void bury(Grave grave, long revivedDay) {
        Chapel chapel = plugin.chapel();
        if (chapel == null) return; // no Friedhof (no open ground found yet): the Kreuz just vanishes
        Location plot = nextFreePlot(chapel);
        BlockFace facing = chapel.crossFacing();
        var cross = crossAt(plot, facing);
        cross.cross().forEach(b -> b.setType(Material.OBSIDIAN));
        fillBelow(cross.cross().getFirst());
        cross.placeHead(grave.head().getState() instanceof Skull old ? old.getPlayerProfile()
                : Bukkit.createProfile(grave.owner(), grave.ownerName()));

        Block signBlock = sign(plot, facing);
        signBlock.setType(Material.DARK_OAK_SIGN);
        fillBelow(signBlock);
        var sign = (Sign) signBlock.getState();
        var front = sign.getSide(Side.FRONT);
        List<String> lines = List.of(grave.ownerName(), "Tod: Tag " + grave.deathDay(), "Wiederbelebt:", "Tag " + revivedDay);
        for (int i = 0; i < lines.size(); i++) front.line(i, Component.text(lines.get(i)));
        sign.update();
        Grave.rotate(signBlock, facing);

        var entries = new ArrayList<Map<?, ?>>(plugin.data().getMapList(KEY));
        entries.add(Map.of("owner", grave.owner().toString(), "name", grave.ownerName(), "x", plot.getBlockX(),
                "y", plot.getBlockY(), "z", plot.getBlockZ(), "died", grave.deathDay(), "revived", revivedDay));
        plugin.data().set(KEY, entries);
        plugin.saveData();
    }

    private Location nextFreePlot(Chapel chapel) {
        var taken = plugin.data().getMapList(KEY).stream()
                .map(m -> new Vector((Integer) m.get("x"), (Integer) m.get("y"), (Integer) m.get("z"))).toList();
        for (Location plot : chapel.plots())
            if (!taken.contains(plot.toVector())) return plot;
        return chapel.addRow(plot -> isFree(plot, chapel.crossFacing())).getFirst();
    }

    /** A new row destroys nothing: its cross, head and sign may only replace air or plants, not a Grab, tree or build. */
    private static boolean isFree(Location plot, BlockFace facing) {
        var cross = crossAt(plot, facing);
        var blocks = new ArrayList<>(cross.cross());
        blocks.add(cross.head());
        blocks.add(sign(plot, facing));
        return blocks.stream().allMatch(b -> b.getType().isAir() || b.isReplaceable());
    }

    private static Block sign(Location plot, BlockFace facing) { return plot.getBlock().getRelative(facing); }

    /** Only the shape of a Kreuz on this plot: cross(), head() and placeHead(). */
    private static Grave crossAt(Location plot, BlockFace facing) {
        return new Grave(null, null, plot.getWorld().getName(), plot.getBlockX(), plot.getBlockY(), plot.getBlockZ(), facing, 0, null);
    }

    /** New rows stand on the chapel's ground level: a cross or sign over a dip gets dirt under it, nothing else changes. */
    private static void fillBelow(Block block) {
        for (Block below = block.getRelative(BlockFace.DOWN); !below.getType().isSolid() && below.getY() > block.getY() - 30;
             below = below.getRelative(BlockFace.DOWN))
            below.setType(Material.DIRT);
    }
}
