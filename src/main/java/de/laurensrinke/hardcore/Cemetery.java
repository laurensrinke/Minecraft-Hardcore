package de.laurensrinke.hardcore;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.Skull;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.sign.Side;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Friedhof fills up: after a Wiederbelebung the Kreuz moves to the next free plot of the {@link Chapel}, with a sign
 * in front. One entry per death in data.yml, key "cemetery": [{owner, name, x, y, z, died, revived}], x/y/z = the plot.
 * When all plots are taken a new row is appended to chapel.plots. The crosses are protected as part of the chapel area.
 */
class Cemetery {
    private static final String KEY = "cemetery";
    private final HardcorePlugin plugin;
    private final ProtectedArea protection;

    Cemetery(HardcorePlugin plugin, ProtectedArea protection) {
        this.plugin = plugin;
        this.protection = protection;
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
        var profile = grave.head().getState() instanceof Skull old ? old.getPlayerProfile() : null;
        Block head = cross.head();
        head.setType(Material.PLAYER_HEAD);
        var skull = (Skull) head.getState();
        if (profile != null) skull.setPlayerProfile(profile);
        else skull.setOwningPlayer(Bukkit.getOfflinePlayer(grave.owner()));
        skull.update(); // before the rotation: update() writes the state's (default) block data back
        rotate(head, facing);

        Block signBlock = plot.getBlock().getRelative(facing);
        signBlock.setType(Material.DARK_OAK_SIGN);
        fillBelow(signBlock);
        var sign = (Sign) signBlock.getState();
        var front = sign.getSide(Side.FRONT);
        List<String> lines = List.of(grave.ownerName(), "Tod: Tag " + grave.deathDay(), "Wiederbelebt:", "Tag " + revivedDay);
        for (int i = 0; i < lines.size(); i++) front.line(i, Component.text(lines.get(i)));
        sign.update();
        rotate(signBlock, facing);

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
        return addRow(chapel);
    }

    /** Appends a row behind the last one, further back if a Grab is in the way. Returns its first plot. */
    @SuppressWarnings("unchecked")
    private Location addRow(Chapel chapel) {
        var plots = chapel.plots();
        List<Location> row = plots.subList(plots.size() - ChapelDesign.PLOT_X.length, plots.size());
        do {
            row = row.stream().map(p -> p.clone().add(chapel.rowStep())).toList();
        } while (row.stream().anyMatch(p -> hitsGrave(p, chapel.crossFacing())));
        var stored = new ArrayList<>((List<Vector>) plugin.data().getList("chapel.plots"));
        row.forEach(p -> stored.add(p.toVector()));
        plugin.data().set("chapel.plots", stored);
        plugin.saveData();
        protection.protect(row.getFirst().getWorld(), chapel.area());
        return row.getFirst();
    }

    /** Would the cross or sign on this plot overwrite a Grab's Kreuz or Player Head? */
    private boolean hitsGrave(Location plot, BlockFace facing) {
        var cross = crossAt(plot, facing);
        var blocks = new ArrayList<>(cross.cross());
        blocks.add(cross.head());
        blocks.add(plot.getBlock().getRelative(facing));
        return blocks.stream().anyMatch(b -> plugin.graves().at(b) != null);
    }

    /** Only the shape of a Kreuz on this plot: cross() and head(). */
    private static Grave crossAt(Location plot, BlockFace facing) {
        return new Grave(null, null, plot.getWorld().getName(), plot.getBlockX(), plot.getBlockY(), plot.getBlockZ(), facing, 0, null);
    }

    /** New rows stand on the chapel's ground level: a cross or sign over a dip gets dirt under it, nothing else changes. */
    private static void fillBelow(Block block) {
        for (Block below = block.getRelative(BlockFace.DOWN); !below.getType().isSolid() && below.getY() > block.getY() - 30;
             below = below.getRelative(BlockFace.DOWN))
            below.setType(Material.DIRT);
    }

    private static void rotate(Block block, BlockFace facing) {
        var data = (Rotatable) block.getBlockData();
        data.setRotation(facing);
        block.setBlockData(data);
    }
}
