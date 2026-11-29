package de.laurensrinke.hardcore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Kapelle and its empty Friedhof as pure data: block-data strings at positions relative to the origin.
 * Origin (0,0,0) is the floor block at the middle of the altar wall; x = east, y = up, z = south.
 * Dark gothic chapel with a west tower: half-octagon choir with the altar wall in the north (z=0), nave z=3..18,
 * tower around z=22 (about 45 blocks high) with the portal at z=25, Friedhof rows from z=29 on.
 * Free of Bukkit types on purpose, so tools/ChapelPreview.java renders the preview from this same definition.
 */
public final class ChapelDesign {
    public record Pos(int x, int y, int z) {}

    /** Bumped whenever the design changes: a world whose chapel has an older version gets it rebuilt (ADR 0001). */
    public static final int VERSION = 2;
    /** The build space: everything from here to MAX is cleared to air before building (y >= 1) and filled up from below (y < 0). */
    public static final Pos MIN = new Pos(-13, 0, -5);
    public static final Pos MAX = new Pos(13, 45, 40);
    /** Item frames hang in these air blocks on the altar wall, facing south. */
    public static final String FRAME_FACING = "SOUTH";
    /** Grabreihen: z of each row's crosses; crosses face south, their sign goes one block further south. */
    public static final int[] ROWS = {29, 33, 37};
    public static final int[] PLOT_X = {-11, -6, 6, 11};
    /** The next row of the Friedhof lies this far south of the last one. */
    public static final int ROW_STEP = 4;

    private static final String[] SOUL_GLASS = {"cyan_stained_glass", "light_blue_stained_glass", "blue_stained_glass", "cyan_stained_glass"};
    /** Nave height, half width, first and last z of the nave. */
    private static final int H = 10, HW = 5, Z0 = 3, Z1 = 18;

    private final Map<Pos, String> blocks = new LinkedHashMap<>();
    private final List<Pos> frameSlots = new ArrayList<>();
    private final List<Pos> plots = new ArrayList<>();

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
        cemetery();
    }

    /** Block data per position, e.g. "minecraft:deepslate_tile_stairs[facing=west]". Unlisted positions in MIN..MAX are air. */
    public Map<Pos, String> blocks() { return blocks; }
    public List<Pos> frameSlots() { return frameSlots; }
    /** The block where each free plot's cross starts (one above the ground). */
    public List<Pos> plots() { return plots; }

    private void ground() {
        for (int x = MIN.x; x <= MAX.x; x++)
            for (int z = MIN.z; z <= MAX.z; z++) {
                int r = pick(x, 0, z, 6, 100);
                set(x, 0, z, r < 8 ? "podzol" : r < 13 ? "coarse_dirt" : r < 16 ? "rooted_dirt" : "grass_block");
            }
        fill(-HW, 0, -4, HW, 0, 25, "polished_deepslate");
        fill(-1, 0, 4, 1, 0, 18, "deepslate_tiles");
        // The path from the portal to the south edge
        for (int z = 26; z <= MAX.z; z++)
            for (int x = -1; x <= 1; x++) {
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
                    if (!sideWall && z != Z1) { set(x, y, z, null); continue; }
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
                set(x2, H + 2, z, "stone_brick_wall");
                set(x2, H + 3, z, "soul_lantern");
                set(s * (HW + 4), 1, z, "stone_brick_stairs[facing=" + inward(s) + "]");
            }
    }

    /** Half-octagon choir north of the nave with a window in every face and a steep pointed roof. */
    private void apse() {
        int r = HW, mm = (int) Math.floor(r * 1.5) - r;
        for (int x = -r - 2; x <= r + 2; x++)
            for (int dz = -r - 2; dz <= 0; dz++) {
                int z = Z0 + dz;
                if (!oct(x, dz, r)) continue;
                boolean shell = !oct(x, dz, r - 1);
                boolean vertex = Math.abs(x) == r && Math.abs(dz) == mm || Math.abs(dz) == r && Math.abs(x) == mm;
                for (int y = 1; y <= H; y++) {
                    if (!shell) { set(x, y, z, null); continue; }
                    if (dz == 0) continue;
                    boolean win = !vertex && y >= 3 && y <= H - 1 && !(Math.abs(x) == r && dz > -mm);
                    set(x, y, z, vertex ? PIER.at(x, y, z) : win ? SOUL_GLASS[pick(x, y, z, 211, SOUL_GLASS.length)] : WALL.at(x, y, z));
                }
                if (vertex) {
                    boolean onSide = Math.abs(x) == r;
                    int bx = onSide ? x + Integer.signum(x) : x, bz = onSide ? z : z - 1;
                    for (int y = 1; y <= H + 1; y++) set(bx, y, bz, WALL.at(bx, y, bz));
                    set(bx, H + 2, bz, "stone_brick_wall");
                    set(bx, H + 3, bz, "soul_lantern");
                }
            }
        for (int k = 0; ; k++) {
            double rr = r + 0.6 - k * 0.55;
            if (rr < 0.4) { set(0, H + 1 + k, Z0, "stone_brick_wall"); break; }
            for (int x = -r - 1; x <= r + 1; x++)
                for (int dz = -r - 1; dz <= 0; dz++)
                    if (oct(x, dz, rr) && !oct(x, dz, rr - 1.3)) set(x, H + 1 + k, Z0 + dz, "polished_blackstone");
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
                for (int x = -d + 1; x <= d - 1; x++) for (int z = Z0 + 1; z < Z1; z++) set(x, y, z, null);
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
                    set(x, y, z, !shell ? null : corner ? "polished_deepslate" : WALL.at(x, y, z));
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
                    if (oct(dx, dz, 2)) { set(dx, y, z, null); continue; }
                    boolean fc = faceCenter(dx, dz);
                    set(dx, y, z, fc && y >= 22 && y <= 25 ? null : fc && y >= 17 && y <= 20 ? "cyan_stained_glass" : WALL.at(dx, y, z));
                }
        set(0, 23, cz, "bell[attachment=ceiling]");
        for (int sx : new int[]{-1, 1})
            for (int sz : new int[]{-1, 1}) pinnacle(3 * sx, 16, cz + 3 * sz);
        for (int dx = -4; dx <= 4; dx++)
            for (int dz = -4; dz <= 4; dz++)
                if (oct(dx, dz, 4)) set(dx, 27, cz + dz, oct(dx, dz, 3) ? "polished_deepslate" : "polished_blackstone_slab");
        int mm = (int) Math.floor(4 * 1.5) - 4;
        for (int sx : new int[]{-1, 1})
            for (int sz : new int[]{-1, 1})
                for (int[] v : new int[][]{{4, mm}, {mm, 4}}) {
                    int x = sx * v[0], z = cz + sz * v[1];
                    set(x, 28, z, "chiseled_stone_bricks");
                    set(x, 29, z, "stone_brick_wall");
                    set(x, 30, z, v[0] == 4 ? "soul_lantern" : "stone_brick_wall");
                }
        spire(cz, 28, 14);
    }

    /** Octagonal spire, openwork: every third ring has openings in the middle of each face, like tracery. */
    private void spire(int cz, int y0, int height) {
        double r0 = 3;
        for (int k = 0; k < height; k++) {
            double rr = r0 * (1 - k / (double) height) + 0.25;
            for (int dx = -3; dx <= 3; dx++)
                for (int dz = -3; dz <= 3; dz++) {
                    if (!oct(dx, dz, rr) || oct(dx, dz, rr - 1)) continue;
                    boolean open = k % 3 == 1 && faceCenter(dx, dz) && rr >= 1.3 && k < height - 3;
                    set(dx, y0 + k, cz + dz, open ? null : "deepslate_tiles");
                }
        }
        int top = y0 + height;
        set(0, top, cz, "stone_brick_wall");
        set(0, top + 1, cz, "stone_brick_wall");
        set(-1, top + 1, cz, "stone_brick_wall");
        set(1, top + 1, cz, "stone_brick_wall");
        set(0, top + 2, cz, "stone_brick_wall");
        set(0, top + 3, cz, "soul_lantern");
    }

    private void pinnacle(int x, int y, int z) {
        set(x, y, z, "chiseled_stone_bricks");
        set(x, y + 1, z, "stone_brick_wall");
        set(x, y + 2, z, "soul_lantern");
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

    /** shortcut: the Friedhof stays in rows in front of the chapel without wall or plants; Friedhofsmauer and Bewuchs come with #15. */
    private void cemetery() {
        for (int row : ROWS)
            for (int px : PLOT_X) {
                fill(px - 1, 0, row, px + 1, 0, row + 1, "coarse_dirt");
                plots.add(new Pos(px, 1, row));
            }
    }

    /** A soul lantern hanging on a chain from top down to lanternY. */
    private void hang(int x, int z, int top, int lanternY) {
        for (int y = lanternY + 1; y <= top; y++) set(x, y, z, "iron_chain[axis=y]");
        set(x, lanternY, z, "soul_lantern[hanging=true]");
    }

    /** Inside the octagon of radius r around the centre. */
    private static boolean oct(int x, int dz, double r) {
        return Math.abs(x) <= r && Math.abs(dz) <= r && Math.abs(x) + Math.abs(dz) <= r * 1.5 + 0.01;
    }

    private static boolean faceCenter(int x, int dz) { return x == 0 || dz == 0 || Math.abs(x) == Math.abs(dz); }

    private static String side(int s) { return s < 0 ? "west" : "east"; }

    private static String inward(int s) { return s < 0 ? "east" : "west"; }

    /** Deterministic scatter, so the chapel looks old but is the same every time: 0 .. n-1 per position. */
    private static int pick(int x, int y, int z, int salt, int n) {
        return Math.floorMod(hash(x + salt * 101, y + salt * 7, z - salt * 13), n);
    }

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

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
        for (int x = x1; x <= x2; x++)
            for (int y = y1; y <= y2; y++)
                for (int z = z1; z <= z2; z++) set(x, y, z, block);
    }
}
