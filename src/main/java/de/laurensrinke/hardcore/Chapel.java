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

import java.util.List;
import java.util.Random;
import java.util.Set;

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
 * </pre>
 */
public final class Chapel {
    static final int RADIUS = 1000;
    private static final int ATTEMPTS = 400;
    /** Open ground: what a forest floor is made of. (Not Tag.DIRT: MockBukkit leaves tags empty.) */
    private static final Set<Material> GROUND = Set.of(Material.GRASS_BLOCK, Material.DIRT, Material.PODZOL,
            Material.COARSE_DIRT, Material.ROOTED_DIRT, Material.MOSS_BLOCK, Material.PALE_MOSS_BLOCK, Material.MUD,
            Material.MYCELIUM);
    /** Wald and Jungle. */
    static final Set<Biome> WOODS = Set.of(Biome.FOREST, Biome.FLOWER_FOREST, Biome.BIRCH_FOREST,
            Biome.OLD_GROWTH_BIRCH_FOREST, Biome.DARK_FOREST, Biome.PALE_GARDEN, Biome.JUNGLE, Biome.SPARSE_JUNGLE,
            Biome.BAMBOO_JUNGLE);

    private final World world;
    private final ConfigurationSection data;
    /** area() for this many plots; the grave search asks contains() for thousands of blocks. */
    private BoundingBox area;
    private int areaPlots = -1;

    private Chapel(World world, ConfigurationSection data) {
        this.world = world;
        this.data = data;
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
        Chapel chapel = new Chapel(world, data);
        protection.protect(world, chapel.area());
        return chapel;
    }

    public Location origin() { return location(data.getVector("origin")); }

    public List<Location> frameSlots() { return locations("frame-slots"); }

    public BlockFace frameFacing() { return BlockFace.valueOf(data.getString("frame-facing")); }

    public List<Location> plots() { return locations("plots"); }

    public BlockFace crossFacing() { return BlockFace.valueOf(data.getString("cross-facing")); }

    public Vector rowStep() { return data.getVector("row-step"); }

    /** Chapel and Friedhof from bedrock to sky, including rows added after building. */
    public BoundingBox area() {
        Vector o = data.getVector("origin");
        BoundingBox box = new BoundingBox(o.getX() + ChapelDesign.MIN.x(), world.getMinHeight(), o.getZ() + ChapelDesign.MIN.z(),
                o.getX() + ChapelDesign.MAX.x() + 1, world.getMaxHeight(), o.getZ() + ChapelDesign.MAX.z() + 1);
        // A plot spans the cross's arms (x +-1) and its sign plus the walkway in front (z +2).
        for (Location p : plots())
            box.union(new BoundingBox(p.getX() - 1, world.getMinHeight(), p.getZ(), p.getX() + 2, world.getMaxHeight(), p.getZ() + 3));
        return box;
    }

    /** Inside {@link #area()}: part of chapel or Friedhof, or the ground and sky over them. */
    public boolean contains(Block block) {
        int plots = data.getList("plots", List.of()).size();
        if (plots != areaPlots) { area = area(); areaPlots = plots; }
        return block.getWorld().equals(world) && area.contains(block.getX() + .5, block.getY() + .5, block.getZ() + .5);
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
                boolean underChapel = Math.abs(x) <= 6 && z <= 24;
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
        plugin.getLogger().info("Kapelle gebaut.");
    }

    /** shortcut: drops the block states MockBukkit does not know (iron bars, chain, hanging lantern); real Paper knows them all. */
    private static BlockData blockData(HardcorePlugin plugin, String type) {
        try {
            return plugin.getServer().createBlockData(type);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Kapelle: " + e.getMessage());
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
