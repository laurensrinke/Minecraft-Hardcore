package de.laurensrinke.hardcore;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Kapelle and its empty Friedhof as pure data: block-data strings at positions relative to the origin.
 * Origin (0,0,0) is the floor block at the middle of the altar wall; x = east, y = up, z = south.
 * Dark gothic chapel with a west tower: half-octagon choir with the altar wall in the north (z=0), nave z=3..18,
 * tower around z=22 (about 45 blocks high) with the portal at z=25, Friedhof rows from z=29 on. Around it the
 * Friedhofsmauer (x = +-17, z -6..52) with the broken gate in the south; the path runs from the portal to z=58.
 * Free of Bukkit types on purpose, so tools/ChapelPreview.java renders the preview from this same definition.
 */
public final class ChapelDesign {
    public record Pos(int x, int y, int z) {}

    /** Bumped whenever the design changes: a world whose chapel has an older version gets it rebuilt (ADR 0001). */
    public static final int VERSION = 3;
    /** The build space: everything from here to MAX is cleared to air before building (y >= 1) and filled up from below (y < 0). */
    public static final Pos MIN = new Pos(-19, 0, -8);
    public static final Pos MAX = new Pos(19, 45, 58);
    /** Item frames hang in these air blocks on the altar wall, facing south. */
    public static final String FRAME_FACING = "SOUTH";
    /** Grabreihen: z of each row's crosses; crosses face south, their sign goes one block further south. */
    public static final int[] ROWS = {29, 33, 37, 41, 45, 49};
    public static final int[] PLOT_X = {-11, -6, 6, 11};
    /** The next row of the Friedhof lies this far south of the last one. */
    public static final int ROW_STEP = 4;

    private static final String[] SOUL_GLASS = {"cyan_stained_glass", "light_blue_stained_glass", "blue_stained_glass", "cyan_stained_glass"};
    /** Nave height, half width, first and last z of the nave. */
    private static final int H = 10, HW = 5, Z0 = 3, Z1 = 18;
    /** Friedhofsmauer: side walls at x = +-WALL_X, north wall at z = WALL_N, south wall with the gate at z = WALL_S. */
    private static final int WALL_X = 17, WALL_N = -6, WALL_S = 52;
    /** Share of the walls that gets vines. */
    private static final double VINES = 0.3;
    /** Not full blocks: nothing grows on or hangs from them. */
    private static final Set<String> PLANTS = Set.of("short_grass", "fern", "tall_grass", "large_fern", "bush", "firefly_bush",
            "lily_of_the_valley", "azure_bluet", "oxeye_daisy", "cornflower", "allium", "brown_mushroom", "red_mushroom",
            "leaf_litter", "vine", "moss_carpet", "candle", "skeleton_skull", "bell");

    private final Map<Pos, String> blocks = new LinkedHashMap<>();
    private final List<Pos> frameSlots = new ArrayList<>();
    private final List<Pos> plots = new ArrayList<>();
    private final Set<Pos> rooms = new HashSet<>();

    private interface Stone { String at(int x, int y, int z); }

    /** Deepslate and blackstone, a little moss; the mix is fixed per position. */
    private static final Stone WALL = (x, y, z) -> switch (pick(x, y, z, 240, 10)) {
        case 0, 1 -> "cracked_deepslate_bricks";
        case 2 -> "deepslate_tiles";
        case 3 -> "polished_blackstone_bricks";
        case 4 -> "mossy_cobblestone";
        default -> "deepslate_bricks";
    };
    private static final Stone PIER = (x, y, z) -> "polished_deepslate";

    public ChapelDesign() {
        ground();
        nave();
        apse();
        roof();
        interior();
        tower();
        cemeteryWall();
        overgrow();
        cemetery();
    }

    /** Block data per position, e.g. "minecraft:deepslate_tile_stairs[facing=west]". Unlisted positions in MIN..MAX are air. */
    public Map<Pos, String> blocks() { return blocks; }
    public List<Pos> frameSlots() { return frameSlots; }
    /** The block where each free plot's cross starts (one above the ground). */
    public List<Pos> plots() { return plots; }
    /** Inside nave, choir, roof space or tower: indoors even where pews or chains stand. */
    public boolean indoors(Pos p) { return rooms.contains(p); }

    private void ground() {
        for (int x = MIN.x; x <= MAX.x; x++)
            for (int z = MIN.z; z <= MAX.z; z++) {
                int r = pick(x, 0, z, 6, 100);
                set(x, 0, z, r < 8 ? "podzol" : r < 13 ? "coarse_dirt" : r < 16 ? "rooted_dirt" : "grass_block");
            }
        fill(-HW, 0, -4, HW, 0, 25, "polished_deepslate");
        fill(-1, 0, 4, 1, 0, 18, "deepslate_tiles");
        // The path from the portal through the gate to the south edge; outside the wall its edges fray
        for (int z = 26; z <= MAX.z; z++)
            for (int x = -1; x <= 1; x++) {
                if (z > WALL_S + 1 && x != 0 && roll(x, 0, z, 62, 5)) continue;
                int r = pick(x, 0, z, 61, 100);
                set(x, 0, z, r < 40 ? "dirt_path" : r < 62 ? "coarse_dirt" : r < 80 ? "mossy_cobblestone" : "gravel");
            }
    }

    /** Thin piers, a tall pointed window in every bay, buttresses with flying buttresses and pinnacles with soul lanterns. */
    private void nave() {
        int bay = 4;
        for (int y = 1; y <= H; y++)
            for (int x = -HW; x <= HW; x++)
                for (int z = Z0; z <= Z1; z++) {
                    boolean sideWall = Math.abs(x) == HW;
                    if (!sideWall && z != Z1) { room(x, y, z); continue; }
                    if (!sideWall) { set(x, y, z, WALL.at(x, y, z)); continue; }
                    int off = (z - Z0) % bay;
                    boolean pier = off == 0 || z == Z1;
                    int top = off == bay / 2 ? H - 1 : H - 2;
                    if (pier) set(x, y, z, PIER.at(x, y, z));
                    else if (y >= 3 && y <= top) set(x, y, z, SOUL_GLASS[pick(x, y, z, 210, SOUL_GLASS.length)]);
                    else set(x, y, z, y == 2 ? "stone_brick_slab[type=top]" : WALL.at(x, y, z));
                }
        for (int z = Z0; z <= Z1; z += bay)
            for (int s : new int[]{-1, 1}) {
                int x1 = s * (HW + 1), x2 = s * (HW + 3);
                for (int y = 1; y <= H + 1; y++) set(x1, y, z, WALL.at(x1, y, z));
                set(x1, H + 2, z, "stone_brick_wall");
                set(s * (HW + 2), 1, z, "stone_brick_stairs[facing=" + inward(s) + "]");
                for (int y = 1; y <= H - 1; y++) set(x2, y, z, WALL.at(x2, y, z));
                set(s * (HW + 2), H, z, "stone_brick_stairs[facing=" + side(s) + ",half=top]");
                set(s * (HW + 2), H + 1, z, "stone_brick_stairs[facing=" + side(s) + "]");
                set(x2, H, z, "chiseled_stone_bricks");
                set(x2, H + 1, z, "stone_brick_wall");
                pinnacle(x2, H + 2, z);
                set(s * (HW + 4), 1, z, "stone_brick_stairs[facing=" + inward(s) + "]");
            }
    }

    /** Half-octagon choir north of the nave with a window in every face and a steep pointed roof. */
    private void apse() {
        int r = HW, vertexOffset = vertexOffset(r);
        for (int x = -r - 2; x <= r + 2; x++)
            for (int dz = -r - 2; dz <= 0; dz++) {
                int z = Z0 + dz;
                if (!oct(x, dz, r)) continue;
                boolean shell = !oct(x, dz, r - 1);
                boolean vertex = Math.abs(x) == r && Math.abs(dz) == vertexOffset || Math.abs(dz) == r && Math.abs(x) == vertexOffset;
                for (int y = 1; y <= H; y++) {
                    if (!shell) { room(x, y, z); continue; }
                    if (dz == 0) continue;
                    boolean win = !vertex && y >= 3 && y <= H - 1 && !(Math.abs(x) == r && dz > -vertexOffset);
                    set(x, y, z, vertex ? PIER.at(x, y, z) : win ? SOUL_GLASS[pick(x, y, z, 211, SOUL_GLASS.length)] : WALL.at(x, y, z));
                }
                if (vertex) {
                    boolean onSide = Math.abs(x) == r;
                    int bx = onSide ? x + Integer.signum(x) : x, bz = onSide ? z : z - 1;
                    for (int y = 1; y <= H + 1; y++) set(bx, y, bz, WALL.at(bx, y, bz));
                    pinnacle(bx, H + 2, bz);
                }
            }
        for (int k = 0; ; k++) {
            double ringRadius = r + 0.6 - k * 0.55;
            if (ringRadius < 0.4) { set(0, H + 1 + k, Z0, "stone_brick_wall"); break; }
            for (int x = -r - 1; x <= r + 1; x++)
                for (int dz = -r - 1; dz <= 0; dz++)
                    if (oct(x, dz, ringRadius) && !oct(x, dz, ringRadius - 1.3)) set(x, H + 1 + k, Z0 + dz, "polished_blackstone");
        }
    }

    /** Steep roof of polished blackstone: every step is two blocks high, gables filled at both ends. */
    private void roof() {
        int y = H + 1;
        for (int d = HW + 1; d >= 1; d--)
            for (int k = 0; k < 2; k++, y++) {
                for (int z = Z0; z <= Z1 + 1; z++)
                    for (int s : new int[]{-1, 1})
                        set(d * s, y, z, k == 0 ? "polished_blackstone" : "polished_blackstone_brick_stairs[facing=" + inward(s) + "]");
                for (int x = -d + 1; x <= d - 1; x++) { set(x, y, Z0, WALL.at(x, y, Z0)); set(x, y, Z1, WALL.at(x, y, Z1)); }
                for (int x = -d + 1; x <= d - 1; x++) for (int z = Z0 + 1; z < Z1; z++) room(x, y, z);
            }
        fill(0, y, Z0, 0, y, Z1 + 1, "polished_blackstone_slab");
    }

    /** Altar wall with 14 item frame places (2 x 7), the altar in front, pews and hanging soul lanterns. */
    private void interior() {
        fill(-3, 1, Z0 - 3, 3, 5, Z0 - 3, "chiseled_stone_bricks");
        for (int y = 3; y <= 4; y++) for (int x = -3; x <= 3; x++) frameSlots.add(new Pos(x, y, Z0 - 2));
        fill(-2, 1, Z0, 2, 1, Z0, "chiseled_stone_bricks");
        set(-2, 2, Z0, "candle[candles=3,lit=true]");
        set(2, 2, Z0, "candle[candles=2,lit=true]");
        set(0, 2, Z0, "skeleton_skull");
        for (int z = Z0 + 3; z <= Z1 - 2; z += 2)
            for (int x = -HW + 1; x <= HW - 1; x++) if (Math.abs(x) >= 2) set(x, 1, z, "dark_oak_stairs[facing=south]");
        hang(0, Z0 + 2, H + 6, H - 2);
        hang(0, Z1 - 2, H + 6, H - 2);
    }

    /** West tower: square below (7 x 7), octagonal above with the belfry, a crown of pinnacles and an openwork spire. */
    private void tower() {
        int cz = 22;
        for (int y = 1; y <= 14; y++)
            for (int x = -3; x <= 3; x++)
                for (int z = cz - 3; z <= cz + 3; z++) {
                    boolean shell = Math.abs(x) == 3 || Math.abs(z - cz) == 3;
                    boolean corner = Math.abs(x) == 3 && Math.abs(z - cz) == 3;
                    if (!shell) room(x, y, z);
                    else set(x, y, z, corner ? "polished_deepslate" : WALL.at(x, y, z));
                }
        for (int y = 7; y <= 11; y++) set(0, y, 25, y == 11 ? "chiseled_stone_bricks" : "cyan_stained_glass");
        for (int s : new int[]{-1, 1})
            for (int z : new int[]{19, 25}) {
                for (int y = 1; y <= 12; y++) set(4 * s, y, z, WALL.at(4 * s, y, z));
                set(4 * s, 13, z, "stone_brick_wall");
                set(4 * s, 14, z, "stone_brick_wall");
            }
        portal(25);
        fill(-1, 1, 18, 1, 3, 19, null);
        fill(-3, 15, 19, 3, 15, 25, "polished_deepslate");
        // Octagonal belfry: windows y 17..20, open arches y 22..25, the bell in the middle
        for (int y = 16; y <= 26; y++)
            for (int dx = -3; dx <= 3; dx++)
                for (int dz = -3; dz <= 3; dz++) {
                    if (!oct(dx, dz, 3)) continue;
                    int z = cz + dz;
                    if (oct(dx, dz, 2)) { room(dx, y, z); continue; }
                    boolean faceMiddle = faceCenter(dx, dz);
                    set(dx, y, z, faceMiddle && y >= 22 && y <= 25 ? null : faceMiddle && y >= 17 && y <= 20 ? "cyan_stained_glass" : WALL.at(dx, y, z));
                }
        set(0, 23, cz, "bell[attachment=ceiling]");
        for (int sx : new int[]{-1, 1})
            for (int sz : new int[]{-1, 1}) {
                set(3 * sx, 16, cz + 3 * sz, "chiseled_stone_bricks");
                pinnacle(3 * sx, 17, cz + 3 * sz);
            }
        for (int dx = -4; dx <= 4; dx++)
            for (int dz = -4; dz <= 4; dz++)
                if (oct(dx, dz, 4)) set(dx, 27, cz + dz, oct(dx, dz, 3) ? "polished_deepslate" : "polished_blackstone_slab");
        int vertexOffset = vertexOffset(4);
        for (int sx : new int[]{-1, 1})
            for (int sz : new int[]{-1, 1})
                for (int[] v : new int[][]{{4, vertexOffset}, {vertexOffset, 4}}) {
                    int x = sx * v[0], z = cz + sz * v[1];
                    set(x, 28, z, "chiseled_stone_bricks");
                    if (v[0] == 4) pinnacle(x, 29, z);
                    else fill(x, 29, z, x, 30, z, "stone_brick_wall");
                }
        spire(cz, 28, 14);
    }

    /** Octagonal spire, openwork: every third ring has openings in the middle of each face, like tracery. */
    private void spire(int cz, int y0, int height) {
        double r0 = 3;
        for (int k = 0; k < height; k++) {
            double ringRadius = r0 * (1 - k / (double) height) + 0.25;
            for (int dx = -3; dx <= 3; dx++)
                for (int dz = -3; dz <= 3; dz++) {
                    if (!oct(dx, dz, ringRadius) || oct(dx, dz, ringRadius - 1)) continue;
                    boolean open = k % 3 == 1 && faceCenter(dx, dz) && ringRadius >= 1.3 && k < height - 3;
                    set(dx, y0 + k, cz + dz, open ? null : "deepslate_tiles");
                }
        }
        int top = y0 + height;
        set(0, top, cz, "stone_brick_wall");
        set(0, top + 1, cz, "stone_brick_wall");
        set(-1, top + 1, cz, "stone_brick_wall");
        set(1, top + 1, cz, "stone_brick_wall");
        pinnacle(0, top + 2, cz);
    }

    /** The stacked pinnacle: a stone brick wall at y with a soul lantern on top. */
    private void pinnacle(int x, int y, int z) {
        set(x, y, z, "stone_brick_wall");
        set(x, y + 1, z, "soul_lantern");
    }

    /** Pointed portal in the south wall at z with a stepped arch in front and a hanging soul lantern. */
    private void portal(int z) {
        fill(-1, 1, z, 1, 4, z, null);
        set(0, 5, z, null);
        set(-1, 5, z, "stone_brick_stairs[facing=west,half=top]");
        set(1, 5, z, "stone_brick_stairs[facing=east,half=top]");
        for (int s : new int[]{-1, 1}) {
            for (int y = 1; y <= 4; y++) set(2 * s, y, z + 1, PIER.at(2 * s, y, z + 1));
            set(2 * s, 5, z + 1, "stone_brick_stairs[facing=" + side(s) + ",half=top]");
            set(s, 6, z + 1, "stone_brick_stairs[facing=" + side(s) + ",half=top]");
        }
        set(0, 7, z + 1, "chiseled_stone_bricks");
        set(0, 8, z + 1, "stone_brick_wall");
        hang(0, z + 1, 6, 4);
        fill(-2, 0, z + 1, 2, 0, z + 3, "stone_bricks");
    }

    /**
     * The Friedhofsmauer: of varying height, partly collapsed with rubble in the grass, soul lanterns on some pillars and old
     * nameless grave markers (walls and slabs) inside. In the south the broken gate: the left half of the arch and the keystone still stand.
     */
    private void cemeteryWall() {
        List<int[]> line = new ArrayList<>();
        for (int x = -WALL_X; x <= WALL_X; x++) { line.add(new int[]{x, WALL_N}); if (Math.abs(x) > 3) line.add(new int[]{x, WALL_S}); }
        for (int z = WALL_N + 1; z < WALL_S; z++) { line.add(new int[]{-WALL_X, z}); line.add(new int[]{WALL_X, z}); }
        for (int[] p : line) {
            int x = p[0], z = p[1];
            double n = noise(x * 0.12 + 3, z * 0.12, 7);
            boolean collapsed = n < 0.3;
            int h = collapsed ? pick(x, 0, z, 8, 2) : 2 + (int) Math.round(1.4 + Math.sin((x + z) * 0.31) * 0.9 + noise(x * 0.5, z * 0.5, 9) * 1.6);
            boolean pillar = !collapsed && (x + z) % 8 == 0;
            if (pillar) h += 2;
            for (int y = 1; y <= h; y++) set(x, y, z, pillar && y == h ? "chiseled_stone_bricks" : ruinStone(x, y, z, 10));
            if (pillar && roll(x, 0, z, 11, 2)) set(x, h + 1, z, "soul_lantern");
            else if (h > 0) switch (pick(x, h, z, 12, 6)) {
                case 0 -> set(x, h + 1, z, "mossy_cobblestone_wall");
                case 1 -> set(x, h + 1, z, "mossy_stone_brick_slab");
                case 2 -> set(x, h + 1, z, "moss_carpet");
                default -> {}
            }
            if (collapsed)
                for (int k = 0; k < 3; k++) {
                    int rx = x + pick(x, k, z, 13, 5) - 2, rz = z + pick(x, k, z, 14, 5) - 2;
                    if (!inside(rx, rz) || isPath(rx, rz) || has(rx, 1, rz)) continue;
                    int r = pick(rx, k, rz, 15, 3);
                    set(rx, 1, rz, r == 0 ? "mossy_stone_brick_slab" : r == 1 ? "cobblestone"
                            : "mossy_cobblestone_stairs[facing=" + new String[]{"east", "west", "north", "south"}[pick(rx, 0, rz, 16, 4)] + "]");
                }
        }
        // The gate: left pillar 8 high with half the arch and the keystone, right pillar broken off at 5
        for (int z = WALL_S; z <= WALL_S + 1; z++) {
            for (int x : new int[]{-4, -3}) for (int y = 1; y <= 8; y++) set(x, y, z, ruinStone(x, y, z, 17));
            for (int x : new int[]{3, 4}) for (int y = 1; y <= 5; y++) set(x, y, z, ruinStone(x, y, z, 17));
            set(-3, 9, z, "chiseled_stone_bricks");
            set(-2, 8, z, "stone_brick_stairs[facing=west,half=top]");
            set(-2, 9, z, "mossy_stone_bricks");
            set(-1, 9, z, "stone_brick_stairs[facing=west,half=top]");
            set(-1, 10, z, "mossy_stone_bricks");
            set(0, 10, z, "chiseled_stone_bricks");
        }
        set(3, 6, WALL_S, "mossy_stone_brick_slab");
        hang(0, WALL_S, 9, 7);
        // The right half of the arch lies in the grass
        String[] debris = {"stone_brick_stairs[facing=east]", "chiseled_stone_bricks", "mossy_stone_bricks", "stone_brick_slab"};
        for (int[] d : new int[][]{{2, 3, 0}, {3, 4, 1}, {4, 2, 0}, {2, 2, 3}, {4, 5, 2}})
            set(d[0], 1, WALL_S + d[1], debris[d[2]]);
        for (int[] g : new int[][]{{-15, 5}, {-15, 10}, {-14, 15}, {-15, 31}, {-14, 50}, {15, 7}, {14, 13}, {15, 18}, {15, 39}, {14, 48}}) {
            set(g[0], 1, g[1], new String[]{"mossy_stone_brick_wall", "cobblestone_wall", "stone_brick_wall"}[pick(g[0], 0, g[1], 18, 3)]);
            if (roll(g[0], 0, g[1], 19, 2)) set(g[0], 2, g[1], "mossy_stone_brick_slab");
        }
    }

    /** Plants on the free ground; vines down the walls, moss and azalea leaves on top of them. Fixed per position like the stone mix. */
    private void overgrow() {
        for (int x = MIN.x; x <= MAX.x; x++)
            for (int z = MIN.z; z <= MAX.z; z++) {
                String g = blocks.get(new Pos(x, 0, z));
                if (has(x, 1, z) || g == null || isPath(x, z) && !roll(x, 0, z, 50, 6)) continue;
                if (!(g.contains("grass") || g.contains("podzol") || g.contains("rooted") || g.contains("dirt_path"))) continue;
                if (isPath(x, z)) { set(x, 1, z, roll(x, 1, z, 51, 2) ? "moss_carpet" : "short_grass"); continue; }
                int r = pick(x, 1, z, 52, 1000);
                String p = r < 300 ? "short_grass" : r < 380 ? "fern" : r < 420 ? "tall_grass" : r < 450 ? "large_fern" : r < 520 ? "leaf_litter"
                        : r < 545 ? "bush" : r < 553 ? "firefly_bush" : r < 575 ? "lily_of_the_valley" : r < 588 ? "azure_bluet"
                        : r < 600 ? "oxeye_daisy" : r < 608 ? "cornflower" : r < 613 ? "allium" : r < 625 ? "brown_mushroom"
                        : r < 632 ? "red_mushroom" : r < 660 ? "moss_carpet" : null;
                if (p == null) continue;
                if (p.equals("tall_grass") || p.equals("large_fern")) {
                    set(x, 1, z, p + "[half=lower]");
                    set(x, 2, z, p + "[half=upper]");
                } else set(x, 1, z, p);
            }
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        String[] attached = {"west", "east", "north", "south"};
        for (var e : new ArrayList<>(blocks.entrySet())) {
            Pos p = e.getKey();
            if (p.y() < 1 || !isFull(e.getValue()) || has(p.x(), p.y() + 1, p.z())) continue; // only from the top of a wall
            double zone = noise(p.x() * 0.25, p.z() * 0.25 + p.y() * 0.1, 53);
            for (int i = 0; i < 4; i++) {
                int ax = p.x() + dirs[i][0], az = p.z() + dirs[i][1];
                if (zone < 1 - VINES || !roll(ax, p.y(), az, 54 + i, 3)) continue;
                for (int y = p.y(); y >= 1 && !has(ax, y, az) && y > p.y() - 2 - pick(ax, 0, az, 58, 6); y--)
                    set(ax, y, az, "vine[" + attached[i] + "=true]");
            }
            if (zone > 0.55) switch (pick(p.x(), p.y(), p.z(), 59, 9)) {
                case 0 -> set(p.x(), p.y() + 1, p.z(), "azalea_leaves[persistent=true]");
                case 1 -> set(p.x(), p.y() + 1, p.z(), "flowering_azalea_leaves[persistent=true]");
                case 2, 3 -> set(p.x(), p.y() + 1, p.z(), "moss_carpet");
                default -> {}
            }
        }
        frameSlots.forEach(f -> set(f.x(), f.y(), f.z(), null)); // the Wegweiser frames need their air
    }

    /**
     * 6 rows of 4 plots inside the wall, left and right of the path. South of the wall the plot columns stay free of plants and
     * rubble: that is where the rows added later go.
     */
    private void cemetery() {
        for (int row : ROWS)
            for (int px : PLOT_X) {
                fill(px - 1, 0, row, px + 1, 0, row + 1, "coarse_dirt");
                fill(px - 1, 1, row, px + 1, 4, row + 1, null);
                plots.add(new Pos(px, 1, row));
            }
        for (int px : PLOT_X) fill(px - 1, 1, WALL_S + 1, px + 1, MAX.y, MAX.z, null);
    }

    /** Weathered stone for the Friedhofsmauer: about ten kinds, moss in patches. */
    private static String ruinStone(int x, int y, int z, int salt) {
        double moss = noise((x + z * 0.7) * 0.22, y * 0.3 + z * 0.15, salt) + (y <= 2 ? 0.2 : 0);
        int r = pick(x, y, z, salt, 100);
        if (moss > 0.62) return r < 45 ? "mossy_stone_bricks" : r < 75 ? "mossy_cobblestone" : r < 85 ? "moss_block" : "cracked_stone_bricks";
        return r < 34 ? "stone_bricks" : r < 52 ? "cracked_stone_bricks" : r < 63 ? "tuff_bricks" : r < 72 ? "andesite" : r < 82 ? "cobblestone"
                : r < 90 ? "mossy_stone_bricks" : r < 95 ? "tuff" : "stone";
    }

    private static boolean isPath(int x, int z) { return Math.abs(x) <= 1 && z >= 26; }

    private static boolean inside(int x, int z) { return x >= MIN.x && x <= MAX.x && z >= MIN.z && z <= MAX.z; }

    /** A whole cube: vines can hang from it, moss can lie on it. */
    private static boolean isFull(String block) {
        String id = block.replaceAll("\\[.*", "").replace("minecraft:", "");
        return !(PLANTS.contains(id) || id.endsWith("_stairs") || id.endsWith("_slab") || id.endsWith("_wall") || id.endsWith("leaves")
                || id.contains("glass") || id.endsWith("lantern") || id.endsWith("chain"));
    }

    private boolean has(int x, int y, int z) { return blocks.containsKey(new Pos(x, y, z)); }

    /** A soul lantern hanging on a chain from top down to lanternY. */
    private void hang(int x, int z, int top, int lanternY) {
        for (int y = lanternY + 1; y <= top; y++) set(x, y, z, "iron_chain[axis=y]");
        set(x, lanternY, z, "soul_lantern[hanging=true]");
    }

    /** Inside the octagon of radius r around the centre. */
    private static boolean oct(int x, int dz, double r) {
        return Math.abs(x) <= r && Math.abs(dz) <= r && Math.abs(x) + Math.abs(dz) <= r * 1.5 + 0.01;
    }

    /** How far from the middle of a side the octagon of radius r has its corners. */
    private static int vertexOffset(int r) { return (int) Math.floor(r * 1.5) - r; }

    private static boolean faceCenter(int x, int dz) { return x == 0 || dz == 0 || Math.abs(x) == Math.abs(dz); }

    private static String side(int s) { return s < 0 ? "west" : "east"; }

    private static String inward(int s) { return s < 0 ? "east" : "west"; }

    /** Deterministic scatter, so the chapel looks old but is the same every time: 0 .. n-1 per position. */
    private static int pick(int x, int y, int z, int salt, int n) {
        return Math.floorMod(hash(x + salt * 101, y + salt * 7, z - salt * 13), n);
    }

    private static boolean roll(int x, int y, int z, int salt, int oneIn) { return pick(x, y, z, salt, oneIn) == 0; }

    /** Smooth value noise 0..1 from the same hash, for patches (moss, collapsed stretches of wall, vines). */
    private static double noise(double x, double z, int salt) {
        int xi = (int) Math.floor(x), zi = (int) Math.floor(z);
        double fx = x - xi, fz = z - zi;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = rnd(xi, zi, salt), b = rnd(xi + 1, zi, salt), c = rnd(xi, zi + 1, salt), d = rnd(xi + 1, zi + 1, salt);
        return (a * (1 - fx) + b * fx) * (1 - fz) + (c * (1 - fx) + d * fx) * fz;
    }

    private static double rnd(int x, int z, int salt) { return pick(x, salt, z, salt, 65536) / 65536.0; }

    public static int hash(int x, int y, int z) {
        int h = x * 0x1f1f1f1f ^ y * 0x5bd1e995 ^ z * 0x27d4eb2d;
        h ^= h >>> 15;
        h *= 0x2c1b3c6d;
        return h ^ h >>> 12;
    }

    /** Sets a block (id without "minecraft:"), or air when block is null. */
    private void set(int x, int y, int z, String block) {
        if (block == null) blocks.remove(new Pos(x, y, z));
        else blocks.put(new Pos(x, y, z), "minecraft:" + block);
    }

    /** Air inside a building. */
    private void room(int x, int y, int z) {
        set(x, y, z, null);
        rooms.add(new Pos(x, y, z));
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
        for (int x = x1; x <= x2; x++)
            for (int y = y1; y <= y2; y++)
                for (int z = z1; z <= z2; z++) set(x, y, z, block);
    }
}
