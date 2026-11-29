package de.laurensrinke.hardcore;

import de.laurensrinke.hardcore.ChapelDesign.Pos;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The Kapelle of the overworld with its Friedhof. Built once per world from {@link ChapelDesign}, then only
 * loaded from data.yml, key "chapel":
 * <pre>
 * chapel:
 *   world: world UUID (another UUID = a new world, so a new chapel is built)
 *   origin: Vector, the floor block in the middle of the altar wall
 *   frame-slots: [Vector]   air blocks on the altar wall where an item frame can hang, facing frame-facing
 *   frame-facing: SOUTH
 *   plots: [Vector]         the lowest block of each Friedhof cross, row by row; free or taken is up to the Friedhof code
 *   cross-facing: SOUTH     crosses face this way, their sign goes one block further
 *   row-step: Vector        offset from one row of plots to the next; a new row = last row + row-step
 *   version: int            the ChapelDesign.VERSION it was built from; missing = 1, the first chapel
 *   area: BoundingBox       the protected area, computed when building and grown with every row; missing = the box of version 1
 * </pre>
 */
public final class Chapel {
    static final int RADIUS = 1000;
    private static final int ATTEMPTS = 400;
    /** Open ground: what a forest floor is made of. (Not Tag.DIRT: MockBukkit leaves tags empty.) */
    private static final Set<Material> GROUND = Set.of(Material.GRASS_BLOCK, Material.DIRT, Material.PODZOL,
            Material.COARSE_DIRT, Material.ROOTED_DIRT, Material.MOSS_BLOCK, Material.PALE_MOSS_BLOCK, Material.MUD,
            Material.MYCELIUM);
    /** Forest and Jungle. */
    static final Set<Biome> WOODS = Set.of(Biome.FOREST, Biome.FLOWER_FOREST, Biome.BIRCH_FOREST,
            Biome.OLD_GROWTH_BIRCH_FOREST, Biome.DARK_FOREST, Biome.PALE_GARDEN, Biome.JUNGLE, Biome.SPARSE_JUNGLE,
            Biome.BAMBOO_JUNGLE);

    private final HardcorePlugin plugin;
    private final World world;
    private final ConfigurationSection data;
    /** Registered with the ProtectedArea once and grown in place by addRow, so new rows are protected at once. */
    private final BoundingBox area;

    private Chapel(HardcorePlugin plugin, World world, ConfigurationSection data, ProtectedArea protection) {
        this.plugin = plugin;
        this.world = world;
        this.data = data;
        if (data.get("area") instanceof BoundingBox stored) area = stored.clone();
        else {
            Vector o = data.getVector("origin");
            area = new BoundingBox(o.getX() - 10, world.getMinHeight(), o.getZ() - 1, o.getX() + 11, world.getMaxHeight(), o.getZ() + 36);
            plots().forEach(this::addToArea);
        }
        protection.protect(world, area);
    }

    /** Loads the overworld's chapel from data.yml, building it first if this world has none yet. */
    static Chapel loadOrBuild(HardcorePlugin plugin, ProtectedArea protection) {
        if (plugin.getServer().getWorlds().isEmpty()) return null; // only in tests that never add a world
        World world = plugin.getServer().getWorlds().getFirst();
        ConfigurationSection data = plugin.data().getConfigurationSection("chapel");
        if (data == null || !world.getUID().toString().equals(data.getString("world"))) {
            Block site = findSite(world, new Random());
            if (site == null) {
                plugin.getLogger().warning("Kein Boden für die Kapelle im Umkreis gefunden; nächster Versuch beim nächsten Start.");
                return null;
            }
            data = plugin.data().createSection("chapel");
            build(plugin, site, data);
            plugin.saveData();
        }
        return new Chapel(plugin, world, data, protection);
    }

    public Location origin() { return location(data.getVector("origin")); }

    public List<Location> frameSlots() { return locations("frame-slots"); }

    public BlockFace frameFacing() { return BlockFace.valueOf(data.getString("frame-facing")); }

    public List<Location> plots() { return locations("plots"); }

    public BlockFace crossFacing() { return BlockFace.valueOf(data.getString("cross-facing")); }

    public Vector rowStep() { return data.getVector("row-step"); }

    /** Chapel and Friedhof from bedrock to sky, including rows added after building. */
    public BoundingBox area() { return area.clone(); }

    /** Inside {@link #area()}: part of chapel or Friedhof, or the ground and sky over them. */
    public boolean contains(Block block) {
        return block.getWorld().equals(world) && area.contains(block.getX() + .5, block.getY() + .5, block.getZ() + .5);
    }

    /**
     * Appends a row of plots behind the last row, one row-step further each time {@code fits} rejects one of its plots.
     * Saves data.yml; the new plots are protected at once. Returns the new row.
     */
    List<Location> addRow(Predicate<Location> fits) {
        var plots = plots();
        List<Location> row = plots.subList(plots.size() - ChapelDesign.PLOT_X.length, plots.size());
        // shortcut: no limit on how far back a row may go (flat forest floor is the norm), cap it if rows end up far away on real maps.
        do row = row.stream().map(p -> p.clone().add(rowStep())).toList();
        while (!row.stream().allMatch(fits));
        var stored = new ArrayList<Object>(data.getList("plots", List.of()));
        row.forEach(p -> { stored.add(p.toVector()); addToArea(p); });
        data.set("plots", stored);
        data.set("area", area.clone());
        plugin.saveData();
        return row;
    }

    /** A plot spans the cross's arms (x +-1) and its sign plus the walkway in front (z +2). */
    private void addToArea(Location p) {
        area.union(new BoundingBox(p.getX() - 1, world.getMinHeight(), p.getZ(), p.getX() + 2, world.getMaxHeight(), p.getZ() + 3));
    }

    private Location location(Vector v) { return v.toLocation(world); }

    @SuppressWarnings("unchecked")
    private List<Location> locations(String key) {
        return ((List<Vector>) data.getList(key, List.of())).stream().map(this::location).toList();
    }

    private static void build(HardcorePlugin plugin, Block ground, ConfigurationSection data) {
        World world = ground.getWorld();
        Vector origin = ground.getLocation().toVector();
        var design = new ChapelDesign();
        for (int x = ChapelDesign.MIN.x(); x <= ChapelDesign.MAX.x(); x++)
            for (int z = ChapelDesign.MIN.z(); z <= ChapelDesign.MAX.z(); z++) {
                for (int y = 0; y <= ChapelDesign.MAX.y(); y++) {
                    Block block = ground.getRelative(x, y, z);
                    String type = design.blocks().get(new Pos(x, y, z));
                    // No physics: panes, stairs and torches keep exactly the designed state.
                    if (type == null) block.setType(Material.AIR, false);
                    else block.setBlockData(blockData(plugin, type), false);
                }
                boolean underChapel = Math.abs(x) <= 9 && z <= 28;
                Material foundation = underChapel ? Material.COBBLED_DEEPSLATE : Material.DIRT;
                for (int y = -1; y >= -30; y--) {
                    Block below = ground.getRelative(x, y, z);
                    if (below.getType().isSolid() && !below.getType().name().endsWith("_LEAVES")) break;
                    below.setType(foundation, false);
                }
            }
        data.set("world", world.getUID().toString());
        data.set("origin", origin);
        data.set("frame-slots", design.frameSlots().stream().map(p -> offset(origin, p)).toList());
        data.set("frame-facing", ChapelDesign.FRAME_FACING);
        data.set("plots", design.plots().stream().map(p -> offset(origin, p)).toList());
        data.set("cross-facing", "SOUTH");
        data.set("row-step", new Vector(0, 0, ChapelDesign.ROW_STEP));
        data.set("version", ChapelDesign.VERSION);
        data.set("area", new BoundingBox(origin.getX() + ChapelDesign.MIN.x(), world.getMinHeight(), origin.getZ() + ChapelDesign.MIN.z(),
                origin.getX() + ChapelDesign.MAX.x() + 1, world.getMaxHeight(), origin.getZ() + ChapelDesign.MAX.z() + 1));
        plugin.getLogger().info("Kapelle gebaut.");
    }

    // shortcut: an unknown block state falls back to the bare block (MockBukkit lacks iron bars, chain, hanging lantern), check the log if the chapel looks wrong on a real server.
    private static BlockData blockData(HardcorePlugin plugin, String type) {
        try {
            return plugin.getServer().createBlockData(type);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Kapelle: unbekannter Block-State, nutze den nackten Block: " + e.getMessage());
            return plugin.getServer().createBlockData(type.replaceAll("\\[.*", ""));
        }
    }

    private static Vector offset(Vector origin, Pos p) {
        return origin.clone().add(new Vector(p.x(), p.y(), p.z()));
    }

    /** A random spot on open ground within RADIUS of the world spawn, in a Wald or Jungle if one is found; null without any open ground. */
    private static Block findSite(World world, Random random) {
        Location spawn = world.getSpawnLocation();
        Block fallback = null;
        for (int i = 0; i < ATTEMPTS; i++) {
            double r = RADIUS * Math.sqrt(random.nextDouble()), angle = random.nextDouble() * 2 * Math.PI;
            int x = spawn.getBlockX() + (int) (r * Math.cos(angle)), z = spawn.getBlockZ() + (int) (r * Math.sin(angle));
            // NO_LEAVES: the forest floor, not the canopy. Ground on top = above ground, not water or a tree trunk.
            Block top = world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if (!GROUND.contains(top.getType())) continue;
            if (WOODS.contains(top.getBiome())) return top;
            if (fallback == null) fallback = top;
        }
        return fallback; // shortcut: no forest hit in ATTEMPTS tries -> any open ground; raise ATTEMPTS if that happens on real maps

    }
}
