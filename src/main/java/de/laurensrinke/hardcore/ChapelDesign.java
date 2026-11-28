package de.laurensrinke.hardcore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Kapelle and its empty Friedhof as pure data: block-data strings at positions relative to the origin.
 * Origin (0,0,0) is the floor block at the middle of the altar wall; x = east, y = up, z = south.
 * The chapel faces south: altar at z=0, entrance tower at z=20..24, Friedhof from z=25 on.
 * Free of Bukkit types on purpose, so tools/ChapelPreview.java renders the preview from this same definition.
 */
public final class ChapelDesign {
    public record Pos(int x, int y, int z) {}

    /** Everything from here to MAX is cleared to air before building (y >= 1) and filled up from below (y < 0). */
    public static final Pos MIN = new Pos(-10, 0, -1);
    public static final Pos MAX = new Pos(10, 30, 35);
    /** Item frames hang in these air blocks on the altar wall, facing south. */
    public static final String FRAME_FACING = "SOUTH";
    /** Grabreihen: z of each row's crosses; crosses face south, their sign goes one block further south. */
    public static final int[] ROWS = {27, 30, 33};
    public static final int[] PLOT_X = {-8, -4, 4, 8};
    /** The next row of the Friedhof lies this far south of the last one. */
    public static final int ROW_STEP = 3;

    private final Map<Pos, String> blocks = new LinkedHashMap<>();
    private final List<Pos> frameSlots = new ArrayList<>();
    private final List<Pos> plots = new ArrayList<>();

    public ChapelDesign() {
        ground();
        nave();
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
            for (int z = MIN.z; z <= MAX.z; z++)
                set(x, 0, z, weathered(x, 0, z, 4) ? "minecraft:podzol" : "minecraft:grass_block");
        fill(-6, 0, -1, 6, 0, 20, "minecraft:cobbled_deepslate");
        fill(-2, 0, 21, 2, 0, 24, "minecraft:cobbled_deepslate");
        fill(-4, 0, 1, 4, 0, 18, "minecraft:polished_deepslate");
        fill(-1, 0, 6, 1, 0, 18, "minecraft:deepslate_tiles");
    }

    private void nave() {
        for (int y = 1; y <= 8; y++) {
            for (int z = 0; z <= 19; z++) { brick(-5, y, z); brick(5, y, z); }
            for (int x = -4; x <= 4; x++) { brick(x, y, 0); brick(x, y, 19); }
        }
        for (int z : new int[]{0, 5, 10, 15, 19})
            for (int x : new int[]{-5, 5}) fill(x, 1, z, x, 6, z, "minecraft:polished_deepslate");
        for (int z = 0; z <= 19; z++) { set(-5, 7, z, "minecraft:deepslate_tiles"); set(5, 7, z, "minecraft:deepslate_tiles"); }
        // Buttresses
        for (int z : new int[]{5, 10, 15}) {
            fill(-6, 1, z, -6, 4, z, "minecraft:deepslate_bricks");
            fill(6, 1, z, 6, 4, z, "minecraft:deepslate_bricks");
            set(-6, 5, z, "minecraft:deepslate_brick_stairs[facing=east]");
            set(6, 5, z, "minecraft:deepslate_brick_stairs[facing=west]");
        }
        // Tall dark windows between the buttresses
        for (int z : new int[]{2, 3, 7, 8, 12, 13, 17})
            for (int x : new int[]{-5, 5}) fill(x, 3, z, x, 5, z, "minecraft:gray_stained_glass_pane[north=true,south=true]");
        doorway(19);
    }

    private void roof() {
        for (int y = 8; y <= 13; y++) {
            int d = 14 - y;
            for (int z = -1; z <= 20; z++) {
                set(-d, y, z, "minecraft:deepslate_tile_stairs[facing=east]");
                set(d, y, z, "minecraft:deepslate_tile_stairs[facing=west]");
            }
            for (int x = -d + 1; x <= d - 1; x++) { brick(x, y, 0); brick(x, y, 19); }
        }
        fill(0, 14, -1, 0, 14, 20, "minecraft:deepslate_tile_slab[type=bottom]");
        set(0, 13, -1, "minecraft:deepslate_tiles");
        // Crying obsidian cross high on the altar wall
        fill(0, 6, 0, 0, 10, 0, "minecraft:crying_obsidian");
        set(-1, 9, 0, "minecraft:crying_obsidian");
        set(1, 9, 0, "minecraft:crying_obsidian");
    }

    private void interior() {
        // Altar dais with a step, the altar table, and the frame wall behind it
        fill(-4, 1, 1, 4, 1, 4, "minecraft:polished_deepslate");
        fill(-3, 1, 5, 3, 1, 5, "minecraft:polished_deepslate_stairs[facing=north]");
        fill(-2, 2, 3, 2, 2, 3, "minecraft:chiseled_deepslate");
        set(-2, 3, 3, "minecraft:candle[candles=3,lit=true]");
        set(2, 3, 3, "minecraft:candle[candles=2,lit=true]");
        set(0, 3, 3, "minecraft:skeleton_skull[rotation=0]");
        for (int y = 3; y <= 4; y++)
            for (int x = -3; x <= 3; x++) frameSlots.add(new Pos(x, y, 1));
        for (int x : new int[]{-4, 4}) {
            fill(x, 2, 1, x, 3, 1, "minecraft:polished_deepslate_wall");
            set(x, 4, 1, "minecraft:soul_lantern");
        }
        // Pews facing the altar, aisle in the middle
        for (int z = 7; z <= 15; z += 2)
            for (int x : new int[]{-4, -3, -2, 2, 3, 4}) set(x, 1, z, "minecraft:dark_oak_stairs[facing=south]");
        // Soul torches on the pillars, soul lanterns hanging over the aisle
        for (int z : new int[]{5, 10, 15}) {
            set(-4, 4, z, "minecraft:soul_wall_torch[facing=east]");
            set(4, 4, z, "minecraft:soul_wall_torch[facing=west]");
        }
        for (int z : new int[]{8, 13}) {
            fill(0, 11, z, 0, 13, z, "minecraft:iron_chain[axis=y]");
            set(0, 10, z, "minecraft:soul_lantern[hanging=true]");
        }
        for (int[] c : new int[][]{{-4, 7, 1}, {4, 7, 1}, {-4, 7, 18}, {4, 7, 18}, {-4, 6, 1}, {4, 8, 2}, {-3, 9, 7},
                {3, 9, 12}, {-4, 2, 15}, {3, 2, 11}, {-4, 2, 4}, {-4, 6, 18}, {-2, 10, 17}})
            set(c[0], c[1], c[2], "minecraft:cobweb");
    }

    private void tower() {
        for (int y = 1; y <= 20; y++)
            for (int x = -2; x <= 2; x++)
                for (int z = 20; z <= 24; z++) {
                    boolean shell = Math.abs(x) == 2 || z == 20 || z == 24;
                    boolean corner = Math.abs(x) == 2 && (z == 20 || z == 24);
                    if (corner) set(x, y, z, "minecraft:polished_deepslate");
                    else if (shell) brick(x, y, z);
                    else blocks.remove(new Pos(x, y, z));
                }
        fill(-1, 0, 21, 1, 0, 23, "minecraft:polished_deepslate");
        fill(-1, 15, 21, 1, 15, 23, "minecraft:deepslate_tiles");
        doorway(24);
        fill(-1, 1, 20, 1, 3, 20, null);
        fill(0, 8, 24, 0, 10, 24, "minecraft:iron_bars");
        // Belfry: railing of iron bars, open arches above, a bell in the middle
        for (int i = -1; i <= 1; i++) {
            set(i, 16, 20, "minecraft:iron_bars[east=true,west=true]");
            set(i, 16, 24, "minecraft:iron_bars[east=true,west=true]");
            set(-2, 16, 22 + i, "minecraft:iron_bars[north=true,south=true]");
            set(2, 16, 22 + i, "minecraft:iron_bars[north=true,south=true]");
            fill(i, 17, 20, i, 18, 20, null);
            fill(i, 17, 24, i, 18, 24, null);
            fill(-2, 17, 22 + i, -2, 18, 22 + i, null);
            fill(2, 17, 22 + i, 2, 18, 22 + i, null);
        }
        set(0, 18, 22, "minecraft:bell[attachment=ceiling,facing=south]");
        fill(-2, 20, 20, 2, 20, 24, "minecraft:deepslate_tiles");
        // Spire with a soul lantern on each corner and one on the tip, seen from far away
        for (int i = -1; i <= 1; i++) {
            set(i, 21, 20, "minecraft:deepslate_tile_stairs[facing=south]");
            set(i, 21, 24, "minecraft:deepslate_tile_stairs[facing=north]");
            set(-2, 21, 22 + i, "minecraft:deepslate_tile_stairs[facing=east]");
            set(2, 21, 22 + i, "minecraft:deepslate_tile_stairs[facing=west]");
        }
        fill(-1, 21, 21, 1, 22, 23, "minecraft:deepslate_tiles");
        for (int x : new int[]{-2, 2})
            for (int z : new int[]{20, 24}) {
                set(x, 21, z, "minecraft:polished_deepslate_wall");
                set(x, 22, z, "minecraft:soul_lantern");
            }
        spireRing(22);
        set(0, 23, 22, "minecraft:deepslate_tiles");
        spireRing(23);
        fill(0, 24, 22, 0, 27, 22, "minecraft:deepslate_tile_wall");
        set(0, 28, 22, "minecraft:soul_lantern");
        for (int[] c : new int[][]{{-1, 3, 21}, {1, 3, 23}, {-1, 10, 23}, {1, 8, 21}, {1, 14, 21}, {-1, 19, 23}})
            set(c[0], c[1], c[2], "minecraft:cobweb");
    }

    /** Four stairs around the spire's centre column at height y. */
    private void spireRing(int y) {
        set(0, y, 21, "minecraft:deepslate_tile_stairs[facing=south]");
        set(0, y, 23, "minecraft:deepslate_tile_stairs[facing=north]");
        set(-1, y, 22, "minecraft:deepslate_tile_stairs[facing=east]");
        set(1, y, 22, "minecraft:deepslate_tile_stairs[facing=west]");
    }

    private void cemetery() {
        fill(-1, 0, 25, 1, 0, MAX.z, "minecraft:dirt_path");
        for (int x : new int[]{-2, 2}) {
            fill(x, 1, 25, x, 2, 25, "minecraft:polished_deepslate_wall");
            set(x, 3, 25, "minecraft:soul_lantern");
        }
        for (int x : new int[]{-10, 10})
            for (int z : new int[]{25, MAX.z}) {
                fill(x, 1, z, x, 2, z, "minecraft:polished_deepslate_wall");
                set(x, 3, z, "minecraft:soul_lantern");
            }
        for (int row : ROWS)
            for (int px : PLOT_X) {
                fill(px - 1, 0, row, px + 1, 0, row + 1, "minecraft:coarse_dirt");
                plots.add(new Pos(px, 1, row));
            }
    }

    /** Pointed doorway through a south-facing wall at z: 3 wide, 3 high, arched to 4. */
    private void doorway(int z) {
        fill(-1, 1, z, 1, 3, z, null);
        blocks.remove(new Pos(0, 4, z));
        set(-1, 4, z, "minecraft:deepslate_brick_stairs[facing=west,half=top]");
        set(1, 4, z, "minecraft:deepslate_brick_stairs[facing=east,half=top]");
    }

    private void brick(int x, int y, int z) {
        set(x, y, z, weathered(x, y, z, 5) ? "minecraft:cracked_deepslate_bricks" : "minecraft:deepslate_bricks");
    }

    /** Deterministic scatter, so the chapel looks old but is the same every time. */
    private static boolean weathered(int x, int y, int z, int oneIn) {
        return Math.floorMod(hash(x, y, z), oneIn) == 0;
    }

    public static int hash(int x, int y, int z) {
        int h = x * 0x1f1f1f1f ^ y * 0x5bd1e995 ^ z * 0x27d4eb2d;
        h ^= h >>> 15;
        h *= 0x2c1b3c6d;
        return h ^ h >>> 12;
    }

    private void set(int x, int y, int z, String block) { blocks.put(new Pos(x, y, z), block); }

    /** Fills the box with block, or removes everything in it when block is null (= air). */
    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
        for (int x = x1; x <= x2; x++)
            for (int y = y1; y <= y2; y++)
                for (int z = z1; z <= z2; z++) {
                    if (block == null) blocks.remove(new Pos(x, y, z));
                    else set(x, y, z, block);
                }
    }
}
