import de.laurensrinke.hardcore.ChapelDesign;
import de.laurensrinke.hardcore.ChapelDesign.Pos;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;

/**
 * Design study, round 3: an enchanted, ancient site (winding path, crumbling cemetery wall, broken gate arch)
 * with four different chapels. Rendered isometrically with the block textures of the local Minecraft client.
 * Run: java -cp build/classes/java/main tmp/varianten/EnchantedChapels.java <out-dir>  (textures in tmp/varianten/tex)
 */
public class EnchantedChapels {
    static final File TEX = new File("tmp/varianten/tex/assets/minecraft/textures/block");
    static final Color SOUL = new Color(0x62d8e4), TEXT = new Color(0xece8e2), MUTED = new Color(0xa7aeb6);
    static final Font TITLE = new Font("Segoe UI Semibold", Font.PLAIN, 34), BODY = new Font("Segoe UI", Font.PLAIN, 20);
    static final int X0 = -24, X1 = 24, Z0 = -16, Z1 = 58;

    // ================= world =================

    static class W {
        final Map<Pos, String> m = new HashMap<>();
        final List<Pos> frames = new ArrayList<>(), plots = new ArrayList<>();
        final int[][] h = new int[X1 - X0 + 1][Z1 - Z0 + 1];
        final Set<Long> path = new HashSet<>();
        static String n(String v) { return v.startsWith("minecraft:") ? v : "minecraft:" + v; }
        void set(int x, int y, int z, String v) { if (v == null) m.remove(new Pos(x, y, z)); else m.put(new Pos(x, y, z), n(v)); }
        void put(int x, int y, int z, String v) { m.putIfAbsent(new Pos(x, y, z), n(v)); }
        boolean has(int x, int y, int z) { return m.containsKey(new Pos(x, y, z)); }
        String get(int x, int y, int z) { return m.get(new Pos(x, y, z)); }
        void fill(int x1, int y1, int z1, int x2, int y2, int z2, String v) {
            for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
                for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                    for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, v);
        }
        int H(int x, int z) { return in(x, z) ? h[x - X0][z - Z0] : 0; }
        static boolean in(int x, int z) { return x >= X0 && x <= X1 && z >= Z0 && z <= Z1; }
        void hang(int x, int z, int top, int lanternY) {
            for (int y = lanternY + 1; y <= top; y++) set(x, y, z, "iron_chain");
            set(x, lanternY, z, "soul_lantern[hanging=true]");
        }
        boolean isPath(int x, int z) { return path.contains(key(x, z)); }
        static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xffffffffL); }
        /** Clears plants and loose cover from a column range before building on it. */
        void clearAbove(int x1, int z1, int x2, int z2) {
            for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) for (int y = H(x, z) + 1; y <= 40; y++) m.remove(new Pos(x, y, z));
        }
    }

    static int pick(int x, int y, int z, int salt, int n) { return Math.floorMod(ChapelDesign.hash(x + salt * 101, y + salt * 7, z - salt * 13), n); }
    static boolean roll(int x, int y, int z, int salt, int oneIn) { return pick(x, y, z, salt, oneIn) == 0; }
    static double rnd(int x, int z, int salt) { return pick(x, salt, z, salt, 65536) / 65536.0; }
    static double noise(double x, double z, int salt) {
        int xi = (int) Math.floor(x), zi = (int) Math.floor(z);
        double fx = x - xi, fz = z - zi;
        fx = fx * fx * (3 - 2 * fx); fz = fz * fz * (3 - 2 * fz);
        double a = rnd(xi, zi, salt), b = rnd(xi + 1, zi, salt), c = rnd(xi, zi + 1, salt), d = rnd(xi + 1, zi + 1, salt);
        return (a * (1 - fx) + b * fx) * (1 - fz) + (c * (1 - fx) + d * fx) * fz;
    }

    /** Weathered stone for walls: clustered moss, lots of different blocks. */
    static String ruinStone(int x, int y, int z, int salt) {
        double moss = noise((x + z * 0.7) * 0.22, y * 0.3 + z * 0.15, salt) + (y <= 2 ? 0.2 : 0);
        int r = pick(x, y, z, salt, 100);
        if (moss > 0.62) return r < 45 ? "mossy_stone_bricks" : r < 75 ? "mossy_cobblestone" : r < 85 ? "moss_block" : "cracked_stone_bricks";
        return r < 34 ? "stone_bricks" : r < 52 ? "cracked_stone_bricks" : r < 63 ? "tuff_bricks" : r < 72 ? "andesite" : r < 82 ? "cobblestone" : r < 90 ? "mossy_stone_bricks" : r < 95 ? "tuff" : "stone";
    }

    static String pathBlock(int x, int z) {
        int r = pick(x, 0, z, 61, 100);
        return r < 34 ? "dirt_path" : r < 52 ? "coarse_dirt" : r < 64 ? "mossy_cobblestone" : r < 74 ? "cobblestone" : r < 82 ? "gravel" : r < 90 ? "mossy_stone_bricks" : r < 95 ? "rooted_dirt" : "moss_block";
    }

    static double pathX(int z) { return 4.5 * Math.sin((z - 38) / 5.5) + 1.5 * Math.sin(z / 2.7); }

    /** Terrain, winding path up the slope, forest, crumbling cemetery wall with a broken gate. */
    static W site(long seedSalt) {
        W w = new W();
        // Heights: a plateau with the chapel and Friedhof, a slope down to the south, bumps in the forest
        for (int x = X0; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++) {
                int hh = 0;
                if (z > 40) hh = -((z - 40) / 4);
                boolean outside = Math.abs(x) > 17 || z < -7;
                if (outside) hh += (int) Math.round(noise(x * 0.15, z * 0.15, 3) * 3 - 0.6);
                w.h[x - X0][z - Z0] = hh;
            }
        for (int z = 39; z <= Z1; z++) {
            int cx = (int) Math.round(pathX(z));
            for (int dx = -1; dx <= 1; dx++) if (dx == 0 || !roll(cx + dx, 0, z, 62, 5)) w.path.add(W.key(cx + dx, z));
        }
        for (int z = 22; z <= 38; z++) for (int x = -1; x <= 1; x++) w.path.add(W.key(x, z));
        for (int x = X0; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++) {
                int top = w.H(x, z);
                for (int y = -7; y < top; y++) {
                    String v = y >= top - 3 ? "dirt" : switch (pick(x, y, z, 4, 5)) { case 0 -> "andesite"; case 1 -> "tuff"; case 2 -> "gravel"; default -> "stone"; };
                    w.set(x, y, z, v);
                }
                String cover;
                if (w.isPath(x, z)) cover = pathBlock(x, z);
                else {
                    double n = noise(x * 0.2, z * 0.2, 5);
                    int r = pick(x, top, z, 6, 100);
                    cover = n > 0.68 ? (r < 60 ? "moss_block" : "grass_block") : n < 0.25 ? (r < 50 ? "podzol" : r < 70 ? "coarse_dirt" : "grass_block")
                            : r < 8 ? "podzol" : r < 13 ? "coarse_dirt" : r < 16 ? "rooted_dirt" : "grass_block";
                }
                w.set(x, top, z, cover);
            }
        // Steps where the path drops
        for (int z = 41; z <= Z1; z++)
            for (int x = X0; x <= X1; x++)
                if (w.isPath(x, z) && w.H(x, z) < w.H(x, z - 1))
                    w.set(x, w.H(x, z) + 1, z, (roll(x, 0, z, 63, 2) ? "mossy_cobblestone_stairs" : "stone_brick_stairs") + "[facing=north]");
        cemeteryWall(w);
        trees(w);
        return w;
    }

    static void cemeteryWall(W w) {
        List<int[]> line = new ArrayList<>();
        for (int x = -17; x <= 17; x++) { line.add(new int[]{x, -7}); if (Math.abs(x) > 3) line.add(new int[]{x, 39}); }
        for (int z = -6; z <= 38; z++) { line.add(new int[]{-17, z}); line.add(new int[]{17, z}); }
        for (int[] p : line) {
            int x = p[0], z = p[1];
            double t = (x + z) * 0.31;
            double n = noise(x * 0.12 + 3, z * 0.12, 7);
            int hw = n < 0.3 ? pick(x, 0, z, 8, 2) : 2 + (int) Math.round(1.4 + Math.sin(t) * 0.9 + noise(x * 0.5, z * 0.5, 9) * 1.6);
            boolean pillar = (Math.abs(x) == 17 || z == -7 || z == 39) && ((x + z) % 8 == 0) && n >= 0.3;
            if (pillar) hw += 2;
            for (int y = 1; y <= hw; y++) w.set(x, y, z, pillar && y == hw ? "chiseled_stone_bricks" : ruinStone(x, y, z, 10));
            if (pillar && roll(x, 0, z, 11, 2)) w.set(x, hw + 1, z, "soul_lantern");
            else if (hw > 0) {
                int r = pick(x, hw, z, 12, 6);
                if (r == 0) w.set(x, hw + 1, z, "mossy_cobblestone_wall");
                else if (r == 1) w.set(x, hw + 1, z, "mossy_stone_brick_slab");
                else if (r == 2) w.set(x, hw + 1, z, "moss_carpet");
            }
            // Rubble where the wall collapsed
            if (n < 0.3)
                for (int k = 0; k < 3; k++) {
                    int rx = x + pick(x, k, z, 13, 5) - 2, rz = z + pick(x, k, z, 14, 5) - 2;
                    if (W.in(rx, rz) && !w.isPath(rx, rz) && !w.has(rx, w.H(rx, rz) + 1, rz))
                        w.set(rx, w.H(rx, rz) + 1, rz, pick(rx, k, rz, 15, 3) == 0 ? "mossy_stone_brick_slab" : pick(rx, k, rz, 15, 3) == 1 ? "cobblestone" : "mossy_cobblestone_stairs[facing=" + new String[]{"east", "west", "north", "south"}[pick(rx, 0, rz, 16, 4)] + "]");
                }
        }
        // Gate: two pillars, the left half of a pointed arch and the keystone survive, the right half lies in the grass
        for (int x : new int[]{-4, -3}) for (int y = 1; y <= 8; y++) for (int z = 39; z <= 40; z++) w.set(x, y, z, ruinStone(x, y, z, 17));
        for (int x : new int[]{3, 4}) for (int y = 1; y <= 5; y++) for (int z = 39; z <= 40; z++) w.set(x, y, z, ruinStone(x, y, z, 17));
        w.set(3, 6, 39, "mossy_stone_brick_slab");
        for (int z = 39; z <= 40; z++) {
            w.set(-3, 9, z, "chiseled_stone_bricks");
            w.set(-2, 8, z, "stone_brick_stairs[facing=west,half=top]");
            w.set(-2, 9, z, "mossy_stone_bricks");
            w.set(-1, 9, z, "stone_brick_stairs[facing=west,half=top]");
            w.set(-1, 10, z, "mossy_stone_bricks");
            w.set(0, 10, z, "chiseled_stone_bricks");
        }
        w.hang(0, 39, 9, 7);
        for (int[] r : new int[][]{{2, 42, 0}, {3, 43, 1}, {1, 44, 2}, {4, 41, 0}, {2, 41, 3}}) {
            int y = w.H(r[0], r[1]) + 1;
            if (w.isPath(r[0], r[1])) continue;
            w.set(r[0], y, r[1], r[2] == 0 ? "stone_brick_stairs[facing=east]" : r[2] == 1 ? "chiseled_stone_bricks" : r[2] == 2 ? "mossy_stone_bricks" : "stone_brick_slab");
        }
        // Old, nameless gravestones along the inside of the wall
        for (int[] g : new int[][]{{-15, 4}, {-15, 9}, {-14, 14}, {15, 6}, {14, 12}, {15, 17}, {-13, 36}, {13, 35}}) {
            String s = pick(g[0], 0, g[1], 18, 3) == 0 ? "mossy_stone_brick_wall" : pick(g[0], 0, g[1], 18, 3) == 1 ? "cobblestone_wall" : "stone_brick_wall";
            w.set(g[0], 1, g[1], s);
            if (roll(g[0], 0, g[1], 19, 2)) w.set(g[0], 2, g[1], "mossy_stone_brick_slab");
        }
        // Lantern posts along the path, some broken
        int side = 1;
        for (int z = 44; z <= Z1 - 2; z += 4) {
            int x = (int) Math.round(pathX(z)) + 3 * side;
            side = -side;
            int y = w.H(x, z) + 1, hh = 1 + pick(x, 0, z, 20, 3);
            for (int k = 0; k < hh; k++) w.set(x, y + k, z, k == 0 ? "mossy_cobblestone_wall" : roll(x, k, z, 21, 2) ? "cobblestone_wall" : "mossy_stone_brick_wall");
            if (!roll(x, 0, z, 22, 4)) w.set(x, y + hh, z, "soul_lantern");
        }
    }

    static void tree(W w, int x, int z, int trunk, int h, double r, String log, String leaves, boolean lanterns) {
        int y0 = w.H(x, z) + 1;
        w.clearAbove(x, z, x + trunk - 1, z + trunk - 1);
        for (int y = y0; y < y0 + h; y++) w.fill(x, y, z, x + trunk - 1, y, z + trunk - 1, log);
        // Roots
        for (int[] d : new int[][]{{-1, 0}, {trunk, 0}, {0, -1}, {0, trunk}})
            if (roll(x + d[0], 0, z + d[1], 31, 2)) w.put(x + d[0], w.H(x + d[0], z + d[1]) + 1, z + d[1], log);
        double cx = x + (trunk - 1) / 2.0, cz = z + (trunk - 1) / 2.0, cy = y0 + h;
        int R = (int) Math.ceil(r);
        for (int dx = -R - 1; dx <= R + 1; dx++)
            for (int dz = -R - 1; dz <= R + 1; dz++)
                for (int dy = -3; dy <= 3; dy++) {
                    int lx = (int) Math.round(cx + dx), lz = (int) Math.round(cz + dz), ly = (int) cy + dy;
                    double d = Math.pow((lx - cx) / r, 2) + Math.pow((lz - cz) / r, 2) + Math.pow((ly - cy - 0.5) / 2.4, 2);
                    if (d <= 1 + noise(lx * 0.6, lz * 0.6 + ly, 32) * 0.35 - 0.1 && W.in(lx, lz)) w.put(lx, ly, lz, leaves);
                }
        // Vines and lanterns hanging from the crown
        int[] hung = {0};
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++) {
                int lx = (int) Math.round(cx + dx), lz = (int) Math.round(cz + dz);
                for (int ly = (int) cy - 3; ly <= cy + 1; ly++) {
                    String v = w.get(lx, ly, lz);
                    if (v == null || !v.contains("leaves") || w.has(lx, ly - 1, lz)) continue;
                    int k = pick(lx, ly, lz, 33, 10);
                    int ground = w.H(lx, lz) + 1;
                    if (lanterns && k == 0 && hung[0]++ < 2 && ly - 3 > ground + 1 && !w.has(lx, ly - 2, lz)) w.hang(lx, lz, ly - 1, ly - 2 - pick(lx, ly, lz, 34, 2));
                    else if (k <= 3) for (int y = ly - 1; y >= Math.max(ground + 1, ly - 1 - pick(lx, ly, lz, 35, 5)) && !w.has(lx, y, lz); y--) w.set(lx, y, lz, "vine");
                    break;
                }
            }
    }

    static void trees(W w) {
        // Tunnel of old trees along the path
        int side = -1;
        for (int z = 43; z <= Z1 - 1; z += 5) {
            int px = (int) Math.round(pathX(z));
            int x = px + side * (5 + pick(0, 0, z, 36, 2));
            side = -side;
            boolean big = roll(x, 0, z, 37, 2);
            tree(w, x, z, big ? 2 : 1, 5 + pick(x, 0, z, 38, 2), big ? 4.6 : 3.6, big ? "dark_oak_log" : "oak_log", big ? "dark_oak_leaves" : "oak_leaves", true);
        }
        // Forest behind and beside the cemetery
        for (int[] t : new int[][]{{-21, -13}, {-14, -12}, {-6, -13}, {3, -12}, {11, -13}, {19, -12}, {-22, -3}, {-21, 7}, {-22, 17}, {-21, 27}, {-22, 37},
                {21, -4}, {22, 8}, {21, 20}, {22, 31}, {-13, 46}, {13, 48}, {-20, 50}, {20, 52}, {-12, 2}})
            tree(w, t[0], t[1], pick(t[0], 0, t[1], 39, 3) == 0 ? 2 : 1, 5 + pick(t[0], 1, t[1], 40, 3), 3.4 + pick(t[0], 2, t[1], 41, 3) * 0.5,
                    pick(t[0], 0, t[1], 42, 3) == 0 ? "oak_log" : "dark_oak_log", pick(t[0], 0, t[1], 42, 3) == 0 ? "oak_leaves" : "dark_oak_leaves", roll(t[0], 0, t[1], 43, 2));
    }

    /** Plants on every free ground block; vines, moss and leaves on everything built. */
    static void overgrow(W w, double vines) {
        for (int x = X0; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++) {
                int y = w.H(x, z) + 1;
                if (w.has(x, y, z) || w.isPath(x, z) && !roll(x, 0, z, 50, 6)) continue;
                String g = w.get(x, y - 1, z);
                if (g == null || !(g.contains("grass") || g.contains("moss") || g.contains("podzol") || g.contains("dirt") && !g.contains("coarse") || g.contains("rooted"))) continue;
                if (w.isPath(x, z)) { w.set(x, y, z, roll(x, 1, z, 51, 2) ? "moss_carpet" : "short_grass"); continue; }
                int r = pick(x, y, z, 52, 1000);
                String p = r < 300 ? "short_grass" : r < 380 ? "fern" : r < 420 ? "tall_grass" : r < 450 ? "large_fern" : r < 520 ? "leaf_litter" : r < 545 ? "bush"
                        : r < 551 ? "firefly_bush" : r < 575 ? "lily_of_the_valley" : r < 588 ? "azure_bluet" : r < 600 ? "oxeye_daisy" : r < 608 ? "cornflower" : r < 613 ? "allium"
                        : r < 625 ? "brown_mushroom" : r < 632 ? "red_mushroom" : r < 642 ? "sweet_berry_bush" : g.contains("moss") && r < 760 ? "moss_carpet" : null;
                if (p == null) continue;
                if (p.equals("tall_grass") || p.equals("large_fern")) {
                    if (w.has(x, y + 1, z)) continue;
                    w.set(x, y, z, p + "[half=lower]");
                    w.set(x, y + 1, z, p + "[half=upper]");
                } else w.set(x, y, z, p);
            }
        // Vines on walls, moss and leaf clumps on wall tops
        List<Map.Entry<Pos, String>> all = new ArrayList<>(w.m.entrySet());
        for (Map.Entry<Pos, String> e : all) {
            Pos p = e.getKey();
            String v = e.getValue();
            if (!isFull(v) || v.contains("leaves") || v.contains("log") || p.y() <= w.H(p.x(), p.z())) continue;
            double zone = noise(p.x() * 0.25, p.z() * 0.25 + p.y() * 0.1, 53);
            int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};
            String[] att = {"west", "east", "north", "south"};
            for (int i = 0; i < 4; i++) {
                int ax = p.x() + dirs[i][0], az = p.z() + dirs[i][2];
                if (w.has(ax, p.y(), az) || zone < 1 - vines || !roll(ax, p.y(), az, 54 + i, 3)) continue;
                if (w.has(p.x(), p.y() + 1, p.z())) continue; // start at the top of a wall
                for (int y = p.y(); y > w.H(ax, az) && !w.has(ax, y, az) && y > p.y() - 2 - pick(ax, 0, az, 58, 6); y--) w.set(ax, y, az, "vine[" + att[i] + "=true]");
            }
            if (!w.has(p.x(), p.y() + 1, p.z()) && zone > 0.55) {
                int r = pick(p.x(), p.y(), p.z(), 59, 9);
                if (r == 0) w.set(p.x(), p.y() + 1, p.z(), "azalea_leaves");
                else if (r == 1) w.set(p.x(), p.y() + 1, p.z(), "flowering_azalea_leaves");
                else if (r <= 3) w.set(p.x(), p.y() + 1, p.z(), "moss_carpet");
            }
        }
    }

    /** Twelve plots in the Friedhof, between gate and chapel. */
    static void plots(W w, int zStart) {
        for (int r = 0; r < 3; r++)
            for (int px : new int[]{-11, -6, 6, 11}) {
                int row = zStart + r * 4;
                w.fill(px - 1, 0, row, px + 1, 0, row + 1, "coarse_dirt");
                w.fill(px - 1, 1, row, px + 1, 1, row + 1, null);
                w.plots.add(new Pos(px, 1, row));
            }
    }

    static void altar(W w, int z, String table) {
        w.fill(-2, 1, z, 2, 1, z, table);
        w.set(-2, 2, z, "candle[candles=3,lit=true]");
        w.set(2, 2, z, "candle[candles=2,lit=true]");
        w.set(0, 2, z, "skeleton_skull");
    }

    /** 14 item frames on a wall facing south; z = the air in front of the wall. */
    static void frameWall(W w, int z, int y) { for (int yy = y; yy <= y + 1; yy++) for (int x = -3; x <= 3; x++) w.frames.add(new Pos(x, yy, z)); }

    // ================= chapels =================

    /** 1: tall gothic facade with rose window and turrets, the nave behind it without a roof. */
    static W gothic() {
        W w = site(1);
        w.clearAbove(-10, -3, 10, 22);
        // Nave walls with pointed windows, partly collapsed
        for (int z = 0; z <= 19; z++)
            for (int s : new int[]{-1, 1}) {
                int x = 6 * s;
                int top = 8 + (int) Math.round(Math.sin(z * 0.5 + s) * 1.5) - (z >= 9 && z <= 12 && s > 0 ? 5 : 0);
                for (int y = 1; y <= top; y++) {
                    int wz = z % 5;
                    boolean window = (wz == 2 || wz == 3) && y >= 2 && y <= 7 - (wz == 3 && y == 7 ? 1 : 0) && z < 18;
                    if (!window) w.set(x, y, z, ruinStone(x, y, z, 70));
                }
                if (z % 5 == 0) {
                    for (int y = 1; y <= 7; y++) w.set(x + s, y, z, ruinStone(x + s, y, z, 71));
                    w.set(x + s, 8, z, "stone_brick_stairs[facing=" + (s < 0 ? "east" : "west") + "]");
                }
            }
        // North wall with the item frames
        for (int x = -6; x <= 6; x++) for (int y = 1; y <= 10 - Math.abs(x) / 2; y++) w.set(x, y, -1, ruinStone(x, y, -1, 72));
        frameWall(w, 0, 3);
        altar(w, 2, "chiseled_stone_bricks");
        w.set(-4, 1, 2, "soul_campfire");
        w.set(4, 1, 2, "soul_campfire");
        for (int x = -5; x <= 5; x++) for (int z = 0; z <= 18; z++) if (!w.has(x, 1, z)) w.set(x, 0, z, roll(x, 0, z, 73, 3) ? "moss_block" : roll(x, 0, z, 74, 2) ? "mossy_stone_bricks" : "stone_bricks");
        // Old rafters, one broken, lanterns hanging from them
        for (int z : new int[]{5, 10, 15})
            for (int x = -5; x <= (z == 10 ? -1 : 5); x++) w.set(x, 9, z, "stripped_dark_oak_log[axis=x]");
        for (int[] l : new int[][]{{-3, 5}, {3, 5}, {-3, 10}, {0, 15}, {3, 15}}) w.hang(l[0], l[1], 8, 6 - pick(l[0], 0, l[1], 75, 2));
        // South facade with gable, portal, rose window
        for (int x = -6; x <= 6; x++) {
            int top = 17 - (int) Math.round(Math.abs(x) * 1.4);
            for (int y = 1; y <= top; y++) for (int z = 19; z <= 20; z++) w.set(x, y, z, ruinStone(x, y, z, 76));
            w.set(x, top + 1, 19, "stone_brick_stairs[facing=" + (x < 0 ? "east" : x > 0 ? "west" : "north") + "]");
        }
        // Portal: stepped pointed arch with mud brick jambs
        for (int z = 19; z <= 21; z++) {
            int wdt = 3 - (21 - z);
            for (int x = -wdt; x <= wdt; x++) for (int y = 1; y <= 4 + (wdt - Math.abs(x)); y++) w.set(x, y, z, null);
            for (int y = 1; y <= 4; y++) { w.set(-wdt - 1, y, z, "mud_bricks"); w.set(wdt + 1, y, z, "mud_bricks"); }
            for (int x = -wdt - 1; x <= wdt + 1; x++) {
                int y = 5 + (wdt + 1 - Math.abs(x));
                w.set(x, y, z, x == 0 ? "chiseled_stone_bricks" : "mud_brick_stairs[facing=" + (x < 0 ? "west" : "east") + ",half=top]");
            }
        }
        w.fill(-3, 0, 21, 3, 0, 23, "mossy_stone_bricks");
        w.hang(0, 20, 7, 5);
        // Rose window: ring and tracery, the upper right part broken out
        int ry = 11;
        for (int x = -4; x <= 4; x++)
            for (int y = ry - 4; y <= ry + 4; y++) {
                double d = Math.hypot(x, y - ry);
                if (d > 3.6) continue;
                boolean ring = d > 2.6, tracery = d < 0.8 || (x == 0 || y == ry) && d < 2.7 || Math.abs(Math.abs(x) - Math.abs(y - ry)) == 0 && d < 2.3;
                boolean broken = x >= 1 && y >= ry + 1 && d > 1.5;
                for (int z = 19; z <= 20; z++) {
                    if (broken && (z == 20 || !ring)) { w.set(x, y, z, null); continue; }
                    if (ring) w.set(x, y, z, z == 20 ? "mud_bricks" : "chiseled_stone_bricks");
                    else if (tracery && z == 19) w.set(x, y, z, "stone_brick_wall");
                    else w.set(x, y, z, null);
                }
            }
        // Turrets with pinnacles, the right one broken off
        for (int s : new int[]{-1, 1}) {
            int top = s < 0 ? 15 : 11;
            for (int y = 1; y <= top; y++) for (int x = 7 * s; Math.abs(x) <= 8; x += s) for (int z = 19; z <= 21; z++) w.set(x, y, z, ruinStone(x, y, z, 77));
            for (int y = 4; y <= top - 2; y += 4) w.set(8 * s, y, 21, "mud_bricks");
            if (s < 0) {
                for (int x = -8; x <= -7; x++) for (int z = 19; z <= 21; z++) w.set(x, 16, z, "stone_brick_stairs[facing=" + (z == 21 ? "north" : "south") + "]");
                w.set(-8, 17, 20, "stone_brick_wall");
                w.set(-7, 17, 20, "stone_brick_wall");
                w.set(-8, 18, 20, "stone_brick_wall");
                w.set(-8, 19, 20, "soul_lantern");
            }
        }
        for (int x : new int[]{-5, -2, 2, 5}) {
            int top = 17 - (int) Math.round(Math.abs(x) * 1.4) + 2;
            w.set(x, top, 19, "stone_brick_wall");
            if (Math.abs(x) == 2) w.set(x, top + 1, 19, "soul_lantern");
        }
        w.set(0, 18, 19, "stone_brick_wall");
        w.set(0, 19, 19, "stone_brick_wall");
        w.set(0, 20, 19, "soul_lantern");
        plots(w, 25);
        overgrow(w, 0.6);
        return w;
    }

    /** 2: an open round temple on a stepped plinth, a pond with stepping stones in front, two old statues. */
    static W shrine() {
        W w = site(2);
        w.clearAbove(-11, -4, 11, 23);
        int cz = 6;
        for (int x = -8; x <= 8; x++)
            for (int z = cz - 8; z <= cz + 8; z++) {
                double d = Math.hypot(x, z - cz);
                if (d <= 7.5) w.set(x, 1, z, d > 6.5 ? (roll(x, 1, z, 80, 3) ? "mossy_cobblestone" : "cut_sandstone") : "smooth_sandstone");
                if (d <= 6.4) w.set(x, 2, z, d > 5.5 ? "cut_sandstone" : roll(x, 2, z, 81, 4) ? "sandstone" : "smooth_sandstone");
                if (d > 5.0 && d <= 6.0) w.set(x, 11, z, "smooth_sandstone");
                if (d > 4.0 && d <= 5.0) w.set(x, 12, z, "cut_sandstone");
                if (d > 3.0 && d <= 4.0) w.set(x, 13, z, "smooth_sandstone");
                if (d > 1.6 && d <= 3.0) w.set(x, 14, z, "cut_sandstone");
                if (d <= 1.6) w.set(x, 15, z, "smooth_sandstone");
                if (d > 5.5 && d <= 6.4) w.set(x, 12, z, "cut_sandstone_slab");
            }
        w.set(0, 16, cz, "chiseled_sandstone");
        w.set(0, 17, cz, "soul_lantern");
        for (int k = 0; k < 8; k++) {
            double a = Math.toRadians(22.5 + 45 * k);
            int x = (int) Math.round(4.6 * Math.sin(a)), z = cz + (int) Math.round(4.6 * Math.cos(a));
            w.set(x, 3, z, "chiseled_sandstone");
            for (int y = 4; y <= 9; y++) w.set(x, y, z, "quartz_pillar");
            w.set(x, 10, z, "chiseled_sandstone");
        }
        w.fill(-5, 10, cz - 5, 5, 10, cz + 5, null);
        for (int x = -6; x <= 6; x++) for (int z = cz - 6; z <= cz + 6; z++) { double d = Math.hypot(x, z - cz); if (d > 4.0 && d <= 5.6) w.set(x, 10, z, "cut_sandstone"); }
        // Stele with the frames, altar, chandelier
        w.fill(-3, 3, cz - 2, 3, 6, cz - 2, "smooth_sandstone");
        w.fill(-3, 7, cz - 2, 3, 7, cz - 2, "sandstone_slab");
        frameWall(w, cz - 1, 4);
        w.fill(-2, 3, cz + 1, 2, 3, cz + 1, "chiseled_sandstone");
        w.set(-2, 4, cz + 1, "candle[candles=3,lit=true]");
        w.set(2, 4, cz + 1, "candle[candles=2,lit=true]");
        w.set(0, 4, cz + 1, "skeleton_skull");
        w.hang(0, cz + 1, 13, 9);
        for (int[] d : new int[][]{{-2, 0}, {2, 0}}) w.hang(d[0], cz + 2, 12, 8);
        for (int x = -2; x <= 2; x++) { w.set(x, 1, cz + 8, "sandstone_stairs[facing=north]"); w.set(x, 2, cz + 7, "sandstone_stairs[facing=north]"); }
        // Pond with lily pads and stepping stones
        for (int x = -10; x <= 10; x++)
            for (int z = 15; z <= 23; z++) {
                double d = Math.pow(x / 10.0, 2) + Math.pow((z - 19) / 4.2, 2);
                if (d > 1 + (noise(x * 0.4, z * 0.4, 82) - 0.5) * 0.3) continue;
                w.set(x, -1, z, roll(x, 0, z, 83, 3) ? "clay" : "mud");
                w.set(x, 0, z, "water");
                w.set(x, 1, z, null);
                if (w.isPath(x, z)) w.set(x, 0, z, (z % 2 == 0) ? "mossy_stone_bricks" : "water");
                else if (roll(x, 0, z, 84, 5)) w.set(x, 1, z, "lily_pad");
            }
        for (int x = -11; x <= 11; x++) for (int z = 14; z <= 24; z++)
            if (!"minecraft:water".equals(w.get(x, 0, z)) && w.get(x, 0, z) != null && !w.has(x, 1, z) && neighbourWater(w, x, z) && roll(x, 0, z, 85, 2))
                w.set(x, 1, z, roll(x, 0, z, 86, 2) ? "tall_grass[half=lower]" : "fern");
        fixTall(w);
        // Two hooded statues
        for (int s : new int[]{-1, 1}) {
            int x = 9 * s, z = 12;
            w.fill(x - 1, 1, z - 1, x + 1, 1, z + 1, "mud_bricks");
            w.fill(x, 2, z, x, 4, z, "packed_mud");
            w.set(x - 1, 4, z, "mud_brick_stairs[facing=east,half=top]");
            w.set(x + 1, 4, z, "mud_brick_stairs[facing=west,half=top]");
            w.set(x, 5, z, "mud_bricks");
            w.set(x, 6, z, "mud_brick_slab");
            w.set(x, 2, z + 1, "mud_brick_stairs[facing=north]");
            w.set(x - s * 2, 1, z + 1, "soul_lantern");
        }
        // Denser forest close around the shrine
        for (int[] t : new int[][]{{-12, -4}, {11, -3}, {-14, 6}, {14, 9}, {-9, -6}, {8, -6}}) tree(w, t[0], t[1], 1, 6, 3.8, "dark_oak_log", "dark_oak_leaves", true);
        plots(w, 27);
        overgrow(w, 0.45);
        return w;
    }

    static boolean neighbourWater(W w, int x, int z) {
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if ("minecraft:water".equals(w.get(x + d[0], 0, z + d[1]))) return true;
        return false;
    }

    static void fixTall(W w) {
        for (Map.Entry<Pos, String> e : new ArrayList<>(w.m.entrySet())) {
            if (!e.getValue().endsWith("[half=lower]")) continue;
            Pos p = e.getKey();
            if (w.has(p.x(), p.y() + 1, p.z())) e.setValue(e.getValue().replace("[half=lower]", "").replace("tall_grass", "short_grass").replace("large_fern", "fern"));
            else w.set(p.x(), p.y() + 1, p.z(), e.getValue().replace("lower", "upper"));
        }
    }

    /** 3: an ancient temple ruin on a terrace with a grand stair, terracotta and granite over mossy stone. */
    static W ancient() {
        W w = site(3);
        w.clearAbove(-11, -4, 11, 24);
        for (int x = -10; x <= 10; x++)
            for (int z = -2; z <= 19; z++)
                for (int y = 1; y <= 3; y++) w.set(x, y, z, y == 3 && Math.abs(x) < 10 && z > -2 && z < 19 ? (roll(x, y, z, 90, 3) ? "moss_block" : roll(x, y, z, 91, 2) ? "mossy_stone_bricks" : "stone_bricks") : ruinStone(x, y, z, 92));
        for (int x = -5; x <= 5; x++) {
            w.set(x, 3, 20, "stone_brick_stairs[facing=north]"); w.fill(x, 1, 20, x, 2, 20, "stone_bricks");
            w.set(x, 2, 21, "mossy_cobblestone_stairs[facing=north]"); w.set(x, 1, 21, "cobblestone");
            w.set(x, 1, 22, "stone_brick_stairs[facing=north]");
        }
        for (int s : new int[]{-1, 1}) { w.fill(6 * s, 1, 20, 6 * s, 3, 22, "mossy_stone_bricks"); w.set(6 * s, 4, 22, "soul_campfire"); }
        String[] upper = {"terracotta", "terracotta", "brown_terracotta", "granite", "polished_granite", "mud_bricks", "bricks", "light_gray_terracotta"};
        java.util.function.BiFunction<int[], Integer, String> mat = (p, salt) -> p[1] <= 8 ? ruinStone(p[0], p[1], p[2], salt) : upper[pick(p[0], p[1], p[2], salt, upper.length)];
        // Walls with irregular, stepped tops
        for (int z = 0; z <= 17; z++)
            for (int s : new int[]{-1, 1}) {
                int x = 8 * s;
                int top = 6 + (int) Math.round(noise(z * 0.35, s * 3, 93) * 9);
                for (int y = 4; y <= top; y++) {
                    boolean arch = z % 6 >= 2 && z % 6 <= 4 && y >= 5 && y <= 9 - (z % 6 == 3 ? 0 : 1);
                    if (!arch) w.set(x, y, z, mat.apply(new int[]{x, y, z}, 94));
                }
            }
        for (int x = -8; x <= 8; x++) for (int y = 4; y <= 12 + (int) (noise(x * 0.4, 0, 95) * 4); y++) w.set(x, y, -1, mat.apply(new int[]{x, y, -1}, 96));
        frameWall(w, 0, 6);
        altar(w, 3, "chiseled_tuff_bricks");
        for (int x = -7; x <= 7; x++) for (int z = 0; z <= 17; z++) w.set(x, 4, z, null);
        w.fill(-2, 4, 3, 2, 4, 3, "chiseled_tuff_bricks");
        w.set(-2, 5, 3, "candle[candles=3,lit=true]");
        w.set(2, 5, 3, "candle[candles=2,lit=true]");
        w.set(0, 5, 3, "skeleton_skull");
        w.m.keySet().removeIf(p -> p.y() == 2 && p.z() == 3 && Math.abs(p.x()) <= 2 && false);
        // Front: a great round arch, crumbling above
        for (int x = -8; x <= 8; x++)
            for (int y = 4; y <= 19; y++) {
                double d = Math.hypot(x, y - 9);
                boolean opening = Math.abs(x) <= 4 && (y <= 9 || d <= 4.5);
                int top = 13 + (int) Math.round(noise(x * 0.45, 7, 97) * 6) - (x > 3 ? 5 : 0);
                if (opening || y > top) continue;
                for (int z = 18; z <= 19; z++) w.set(x, y, z, d <= 6.3 && !opening ? (y >= 8 ? (z == 19 ? "polished_granite" : "terracotta") : "mossy_stone_bricks") : mat.apply(new int[]{x, y, z}, 98));
            }
        w.set(0, 14, 19, "oxidized_cut_copper");
        w.set(-1, 14, 19, "oxidized_copper");
        w.set(1, 14, 19, "oxidized_cut_copper_slab");
        w.hang(0, 18, 13, 10);
        w.hang(-3, 18, 11, 8);
        // Glow berries and vines from the arch
        for (int x = -5; x <= 5; x++) {
            int y = 4;
            while (y < 20 && !w.has(x, y, 18)) y++;
            if (y >= 20 || y < 8 || !roll(x, 0, 18, 99, 2)) continue;
            for (int k = y - 1; k >= y - 1 - pick(x, 0, 18, 100, 4); k--) if (!w.has(x, k, 18)) w.set(x, k, 18, roll(x, k, 18, 101, 3) ? "cave_vines_lit" : "cave_vines");
        }
        // Broken columns inside
        for (int z : new int[]{5, 11}) for (int x : new int[]{-4, 4}) {
            int h = 4 + pick(x, 0, z, 102, 6);
            for (int y = 4; y < 4 + h; y++) w.set(x, y, z, y == 4 ? "chiseled_stone_bricks" : y > 9 ? "polished_granite" : "stone_bricks");
            if (h < 8) w.set(x, 4 + h, z, "soul_lantern");
        }
        // Rubble on the stair
        for (int[] r : new int[][]{{-3, 4, 19}, {4, 3, 21}, {-5, 2, 22}, {2, 2, 22}}) w.set(r[0], r[1], r[2], pick(r[0], 0, r[2], 103, 2) == 0 ? "terracotta" : "granite");
        plots(w, 26);
        overgrow(w, 0.55);
        return w;
    }

    /** 4: a whole old church, roof and tower intact, weathered and grown over, coloured glass. */
    static W church() {
        W w = site(4);
        w.clearAbove(-10, -4, 10, 24);
        String[] glass = {"purple_stained_glass", "blue_stained_glass", "magenta_stained_glass", "cyan_stained_glass"};
        for (int y = 1; y <= 7; y++)
            for (int x = -6; x <= 6; x++)
                for (int z = 0; z <= 17; z++) {
                    boolean shell = Math.abs(x) == 6 || z == 0 || z == 17;
                    if (!shell) continue;
                    boolean window = Math.abs(x) == 6 && z % 4 == 2 && y >= 3 && y <= 6;
                    String v = y == 1 ? (roll(x, y, z, 110, 2) ? "mossy_cobblestone" : "cobblestone") : ruinStone(x, y, z, 111);
                    w.set(x, y, z, window ? glass[pick(x, y, z, 112, 4)] : v);
                }
        for (int z : new int[]{0, 4, 8, 12, 16}) for (int s : new int[]{-1, 1}) {
            for (int y = 1; y <= 5; y++) w.set(7 * s, y, z, ruinStone(7 * s, y, z, 113));
            w.set(7 * s, 6, z, "stone_brick_stairs[facing=" + (s < 0 ? "east" : "west") + "]");
        }
        // Roof of deepslate tiles with a hole and moss
        for (int y = 8; y <= 14; y++) {
            int d = 15 - y;
            for (int z = -1; z <= 18; z++) {
                for (int s : new int[]{-1, 1}) {
                    boolean hole = s > 0 && z >= 6 && z <= 9 && y >= 9 && y <= 11;
                    if (hole) continue;
                    String st = (roll(d * s, y, z, 114, 5) ? "mossy_cobblestone_stairs" : "deepslate_tile_stairs") + "[facing=" + (s < 0 ? "east" : "west") + "]";
                    w.set(d * s, y, z, st);
                }
                if (z == 0 || z == 17) for (int x = -d + 1; x <= d - 1; x++) w.set(x, y, z, ruinStone(x, y, z, 115));
            }
        }
        w.fill(0, 15, -1, 0, 15, 18, "deepslate_tile_slab");
        // Cross on the north gable
        w.fill(0, 15, 0, 0, 18, 0, "stone_brick_wall");
        w.set(-1, 17, 0, "stone_brick_wall");
        w.set(1, 17, 0, "stone_brick_wall");
        // Tower in front with belfry, spire and cross
        for (int y = 1; y <= 17; y++)
            for (int x = -3; x <= 3; x++)
                for (int z = 17; z <= 23; z++) {
                    boolean shell = Math.abs(x) == 3 || z == 17 || z == 23;
                    if (!shell) { w.set(x, y, z, null); continue; }
                    boolean belfry = y >= 13 && y <= 15 && (Math.abs(x) <= 1 || z >= 19 && z <= 21);
                    boolean window = y >= 8 && y <= 10 && x == 0 && z == 23;
                    w.set(x, y, z, belfry ? null : window ? glass[pick(x, y, z, 116, 4)] : Math.abs(x) == 3 && (z == 17 || z == 23) ? "stone_bricks" : ruinStone(x, y, z, 117));
                }
        w.set(0, 14, 20, "bell[attachment=ceiling]");
        w.fill(-3, 16, 17, 3, 16, 23, "stone_bricks");
        w.fill(-2, 16, 18, 2, 16, 22, null);
        for (int i = 0; i < 4; i++) {
            int h = 3 - i, y = 18 + i;
            for (int x = -h; x <= h; x++)
                for (int z = 20 - h; z <= 20 + h; z++) {
                    String st = x == -h ? "east" : x == h ? "west" : z == 20 - h ? "south" : z == 20 + h ? "north" : null;
                    w.set(x, y, z, st == null ? "deepslate_tiles" : "deepslate_tile_stairs[facing=" + st + "]");
                }
        }
        w.fill(0, 22, 20, 0, 25, 20, "stone_brick_wall");
        w.set(-1, 24, 20, "stone_brick_wall");
        w.set(1, 24, 20, "stone_brick_wall");
        for (int x : new int[]{-3, 3}) for (int z : new int[]{17, 23}) w.set(x, 17, z, "soul_lantern");
        // Door, steps, lanterns beside it
        w.fill(-1, 1, 23, 1, 3, 23, null);
        w.fill(-1, 1, 17, 1, 3, 17, null);
        w.set(0, 4, 23, null);
        w.set(-1, 4, 23, "stone_brick_stairs[facing=west,half=top]");
        w.set(1, 4, 23, "stone_brick_stairs[facing=east,half=top]");
        for (int x = -2; x <= 2; x++) w.set(x, 1, 24, "stone_brick_slab");
        for (int s : new int[]{-1, 1}) { w.set(2 * s, 3, 24, "mossy_stone_brick_wall"); w.set(2 * s, 4, 24, "soul_lantern"); }
        frameWall(w, 1, 3);
        altar(w, 3, "chiseled_stone_bricks");
        for (int z = 6; z <= 14; z += 2) for (int x : new int[]{-4, -3, -2, 2, 3, 4}) w.set(x, 1, z, "dark_oak_stairs[facing=south]");
        w.hang(0, 9, 13, 8);
        w.hang(0, 13, 13, 8);
        plots(w, 27);
        overgrow(w, 0.75);
        return w;
    }

    // ================= round 4: intact roofs, tall towers =================

    interface M { String at(int x, int y, int z); }

    /** Walls of a rectangular nave from z0 (altar, north) to z1 (south); windows every `every` blocks on the long sides. */
    static void nave(W w, int hw, int z0, int z1, int wallH, M m, M base, String[] glass, int every, int winLow, int winHigh) {
        for (int y = 1; y <= wallH; y++)
            for (int x = -hw; x <= hw; x++)
                for (int z = z0; z <= z1; z++) {
                    if (!(Math.abs(x) == hw || z == z0 || z == z1)) { w.set(x, y, z, null); continue; }
                    boolean win = Math.abs(x) == hw && (z - z0) % every == every / 2 && y >= winLow && y <= winHigh && z > z0 + 1 && z < z1 - 1;
                    w.set(x, y, z, win ? glass[pick(x, y, z, 120, glass.length)] : y == 1 && base != null ? base.at(x, y, z) : m.at(x, y, z));
                }
    }

    /** Gable roof with overhang, gable walls filled at z0 and z1, ridge slab on top. Returns the ridge height. */
    static int roof(W w, int hw, int z0, int z1, int y0, String stair, String ridge, M gable, int mossOneIn) {
        int y = y0;
        for (int d = hw + 1; d >= 1; d--, y++) {
            for (int z = z0 - 1; z <= z1 + 1; z++)
                for (int s : new int[]{-1, 1}) {
                    String st = mossOneIn > 0 && roll(d * s, y, z, 121, mossOneIn) ? "mossy_cobblestone_stairs" : stair;
                    w.set(d * s, y, z, st + "[facing=" + (s < 0 ? "east" : "west") + "]");
                }
            for (int x = -d + 1; x <= d - 1; x++) { w.set(x, y, z0, gable.at(x, y, z0)); w.set(x, y, z1, gable.at(x, y, z1)); }
        }
        w.fill(0, y, z0 - 1, 0, y, z1 + 1, ridge);
        return y;
    }

    /** Hollow square tower around (0, cz); belfry openings in [b0, b1]. */
    static void tower(W w, int half, int cz, int y0, int y1, M m, String corner, int b0, int b1) {
        for (int y = y0; y <= y1; y++)
            for (int x = -half; x <= half; x++)
                for (int z = cz - half; z <= cz + half; z++) {
                    boolean shell = Math.abs(x) == half || Math.abs(z - cz) == half;
                    if (!shell) { w.set(x, y, z, null); continue; }
                    boolean isCorner = Math.abs(x) == half && Math.abs(z - cz) == half;
                    boolean open = y >= b0 && y <= b1 && !isCorner && (Math.abs(x) < half - 0 && Math.abs(x) <= half - 2 || Math.abs(z - cz) <= half - 2);
                    w.set(x, y, z, open ? null : isCorner && corner != null ? corner : m.at(x, y, z));
                }
    }

    /** Square pyramid spire, steep: shrinks by one every `step` layers. Returns the top y. */
    static int spire(W w, int cx, int cz, int half, int y0, int step, String stair, String solid) {
        int y = y0;
        for (int h = half; h >= 1; h--)
            for (int k = 0; k < step; k++, y++)
                for (int x = -h; x <= h; x++)
                    for (int z = -h; z <= h; z++) {
                        String st = x == -h ? "east" : x == h ? "west" : z == -h ? "south" : z == h ? "north" : null;
                        boolean edge = st != null;
                        if (k < step - 1 && edge) { w.set(cx + x, y, cz + z, solid); continue; }
                        w.set(cx + x, y, cz + z, st == null ? solid : stair + "[facing=" + st + "]");
                    }
        return y;
    }

    static void cone(W w, int cx, int cz, double r0, int y0, int height, M m) {
        for (int i = 0; i < height; i++) {
            double r = r0 * (1 - i / (double) height);
            for (int x = (int) -Math.ceil(r0); x <= Math.ceil(r0); x++)
                for (int z = (int) -Math.ceil(r0); z <= Math.ceil(r0); z++) {
                    double d = Math.hypot(x, z);
                    if (d <= r + 0.35) w.set(cx + x, y0 + i, cz + z, m.at(cx + x, y0 + i, cz + z));
                }
        }
    }

    static void finial(W w, int x, int y, int z, String post, int h) {
        for (int k = 0; k < h; k++) w.set(x, y + k, z, post);
        w.set(x, y + h, z, "soul_lantern");
    }

    static void interior(W w, int z0, int z1, int hw, int ridgeY, int wallH, String table) {
        frameWall(w, z0 + 1, 3);
        altar(w, z0 + 3, table);
        for (int z = z0 + 6; z <= z1 - 3; z += 2)
            for (int x = -hw + 2; x <= hw - 2; x++) if (Math.abs(x) >= 2) w.set(x, 1, z, "dark_oak_stairs[facing=south]");
        for (int z = z0 + 5; z <= z1 - 2; z += 5) w.hang(0, z, ridgeY - 1, wallH);
    }

    static void door(W w, int z, String archStair) {
        w.fill(-1, 1, z, 1, 3, z, null);
        w.set(0, 4, z, null);
        w.set(-1, 4, z, archStair + "[facing=west,half=top]");
        w.set(1, 4, z, archStair + "[facing=east,half=top]");
    }

    /** 1: gothic chapel, slate roof, buttresses, a 7x7 tower with a needle spire. */
    static W gothicSpire() {
        W w = site(11);
        w.clearAbove(-11, -4, 11, 25);
        M m = (x, y, z) -> ruinStone(x, y, z, 130);
        String[] glass = {"purple_stained_glass", "blue_stained_glass", "magenta_stained_glass", "blue_stained_glass"};
        nave(w, 6, 0, 17, 8, m, (x, y, z) -> roll(x, y, z, 131, 2) ? "mossy_cobblestone" : "cobblestone", glass, 4, 3, 6);
        for (int z : new int[]{0, 4, 8, 12, 16})
            for (int s : new int[]{-1, 1}) {
                for (int y = 1; y <= 6; y++) w.set(7 * s, y, z, m.at(7 * s, y, z));
                w.set(7 * s, 7, z, "stone_brick_stairs[facing=" + (s < 0 ? "east" : "west") + "]");
                w.set(8 * s, 1, z, "stone_brick_stairs[facing=" + (s < 0 ? "east" : "west") + "]");
            }
        int ridge = roof(w, 6, 0, 17, 9, "deepslate_tile_stairs", "deepslate_tile_slab", m, 7);
        finial(w, 0, ridge + 1, -1, "stone_brick_wall", 1);
        interior(w, 0, 17, 6, ridge, 8, "chiseled_stone_bricks");
        tower(w, 3, 21, 1, 22, m, "stone_bricks", 17, 20);
        door(w, 24, "stone_brick_stairs");
        w.fill(-1, 1, 17, 1, 3, 18, null);
        // Round window in the tower front, clock-like
        for (int x = -2; x <= 2; x++) for (int y = 9; y <= 13; y++) if (Math.hypot(x, y - 11) <= 1.6) w.set(x, y, 24, "purple_stained_glass");
        for (int x = -2; x <= 2; x++) for (int y = 9; y <= 13; y++) { double d = Math.hypot(x, y - 11); if (d > 1.6 && d <= 2.4) w.set(x, y, 24, "chiseled_stone_bricks"); }
        w.set(0, 18, 21, "bell[attachment=ceiling]");
        w.fill(-3, 23, 18, 3, 23, 24, "stone_bricks");
        for (int x : new int[]{-3, 3}) for (int z : new int[]{18, 24}) finial(w, x, 24, z, "stone_brick_wall", 2);
        int top = spire(w, 0, 21, 2, 24, 4, "deepslate_tile_stairs", "deepslate_tiles");
        finial(w, 0, top, 21, "stone_brick_wall", 2);
        w.set(-1, top + 1, 21, "stone_brick_wall");
        w.set(1, top + 1, 21, "stone_brick_wall");
        for (int s : new int[]{-1, 1}) finial(w, 2 * s, 1, 25, "mossy_stone_brick_wall", 2);
        plots(w, 28);
        overgrow(w, 0.5);
        return w;
    }

    /** 2: romanesque chapel with an apse and a round tower with a conical roof. */
    static W roundTower() {
        W w = site(12);
        w.clearAbove(-11, -6, 11, 26);
        M m = (x, y, z) -> switch (pick(x, y, z, 140, 9)) { case 0, 1 -> "cobblestone"; case 2 -> "mossy_cobblestone"; case 3 -> "andesite"; case 4 -> "tuff"; case 5 -> "stone"; default -> ruinStone(x, y, z, 141); };
        nave(w, 5, 0, 16, 7, m, null, new String[]{"glass"}, 4, 4, 5);
        int ridge = roof(w, 5, 0, 16, 8, "spruce_stairs", "spruce_slab", m, 9);
        // Apse: half round, half cone roof
        for (int x = -5; x <= 5; x++)
            for (int z = -5; z <= 0; z++) {
                double d = Math.hypot(x, z);
                if (d > 3.5 && d <= 4.5) for (int y = 1; y <= 6; y++) w.set(x, y, z, y == 4 && Math.abs(x) <= 1 ? "glass" : m.at(x, y, z));
                else if (d <= 3.5 && z < 0) for (int y = 1; y <= 6; y++) w.set(x, y, z, "dirt");
                for (int y = 7; y <= 10; y++) {
                    double r = 4.6 - (y - 7) * 1.3;
                    if (d <= r && d > r - 1.3 && z <= 0) w.set(x, y, z, "spruce_planks");
                }
            }
        interior(w, 0, 16, 5, ridge, 7, "polished_andesite");
        // Round tower in front
        int cz = 21;
        for (int x = -5; x <= 5; x++)
            for (int z = cz - 5; z <= cz + 5; z++) {
                double d = Math.hypot(x, z - cz);
                for (int y = 1; y <= 25; y++) {
                    if (d <= 3.0) { w.set(x, y, z, null); continue; }
                    if (d > 4.0) continue;
                    boolean slit = (y == 8 || y == 9 || y == 14 || y == 15) && (x == 0 || z == cz);
                    boolean bell = y >= 21 && y <= 23 && (Math.abs(x) <= 1 || Math.abs(z - cz) <= 1);
                    w.set(x, y, z, slit || bell ? null : y == 26 ? "cobblestone" : m.at(x, y, z));
                }
                if (d <= 4.6 && d > 3.6) w.set(x, 26, z, "spruce_slab");
            }
        w.set(0, 22, cz, "bell[attachment=ceiling]");
        cone(w, 0, cz, 4.4, 26, 10, (x, y, z) -> roll(x, y, z, 142, 6) ? "mossy_cobblestone" : "spruce_planks");
        finial(w, 0, 36, cz, "spruce_fence", 2);
        door(w, cz + 4, "cobblestone_stairs");
        w.fill(-1, 1, cz + 3, 1, 3, cz + 3, null);
        w.fill(-1, 1, 16, 1, 3, 18, null);
        for (int s : new int[]{-1, 1}) { w.set(2 * s, 1, cz + 5, "mossy_cobblestone_wall"); w.set(2 * s, 2, cz + 5, "soul_lantern"); }
        plots(w, 28);
        overgrow(w, 0.55);
        return w;
    }

    /** 3: dark wooden church on a stone base, a tiered tower rising out of the roof. */
    static W woodTower() {
        W w = site(13);
        w.clearAbove(-11, -4, 11, 25);
        M wood = (x, y, z) -> pick(x, 0, z, 150, 5) == 0 ? "stripped_spruce_log" : "spruce_planks";
        M base = (x, y, z) -> roll(x, y, z, 151, 2) ? "mossy_cobblestone" : "cobblestone";
        nave(w, 5, 0, 18, 7, (x, y, z) -> y <= 2 ? base.at(x, y, z) : (Math.abs(x) == 5 && (z == 0 || z == 18) || z % 6 == 0 && Math.abs(x) == 5) ? "stripped_dark_oak_log" : wood.at(x, y, z),
                null, new String[]{"light_gray_stained_glass"}, 3, 4, 5);
        int ridge = roof(w, 5, 0, 18, 8, "dark_oak_stairs", "dark_oak_slab", (x, y, z) -> "spruce_planks", 0);
        for (int z : new int[]{-1, 19}) finial(w, 0, ridge + 1, z, "spruce_fence", 1);
        // Lean-to porch along both sides
        for (int z = 0; z <= 18; z++) for (int s : new int[]{-1, 1}) {
            w.set(6 * s, 4, z, "spruce_stairs[facing=" + (s < 0 ? "east" : "west") + "]");
            w.set(7 * s, 3, z, "spruce_slab[type=top]");
            if (z % 3 == 0) w.fill(7 * s, 1, z, 7 * s, 2, z, "spruce_fence");
            else if (z % 6 == 2) w.set(7 * s, 2, z, "soul_lantern[hanging=true]");
        }
        interior(w, 0, 18, 5, ridge, 7, "stripped_dark_oak_log");
        // Tower: base from the ground at the front, three tiers, needle on top
        tower(w, 3, 22, 1, 15, (x, y, z) -> y <= 2 ? base.at(x, y, z) : Math.abs(x) == 3 && Math.abs(z - 22) == 3 ? "stripped_dark_oak_log" : wood.at(x, y, z), null, 99, 0);
        door(w, 25, "spruce_stairs");
        w.fill(-1, 1, 18, 1, 3, 19, null);
        int y = 16;
        int[][] tiers = {{4, 3}, {3, 2}, {2, 1}};
        for (int[] t : tiers) {
            int h = t[0];
            for (int x = -h; x <= h; x++) for (int z = 22 - h; z <= 22 + h; z++) {
                String st = x == -h ? "east" : x == h ? "west" : z == 22 - h ? "south" : z == 22 + h ? "north" : null;
                if (st != null) w.set(x, y, z, "dark_oak_stairs[facing=" + st + "]");
            }
            int core = t[1];
            for (int k = 1; k <= 4; k++) for (int x = -core; x <= core; x++) for (int z = 22 - core; z <= 22 + core; z++) {
                boolean shell = Math.abs(x) == core || Math.abs(z - 22) == core;
                boolean open = k >= 2 && k <= 3 && (x == 0 || z == 22) && core > 1;
                w.set(x, y + k, z, shell && !open ? (Math.abs(x) == core && Math.abs(z - 22) == core ? "stripped_dark_oak_log" : "spruce_planks") : null);
            }
            for (int x : new int[]{-h, h}) for (int z : new int[]{22 - h, 22 + h}) w.set(x, y - 1, z, "soul_lantern[hanging=true]");
            y += 5;
        }
        w.set(0, 18, 22, "bell[attachment=ceiling]");
        int top = spire(w, 0, 22, 1, y, 3, "dark_oak_stairs", "dark_oak_planks");
        finial(w, 0, top, 22, "spruce_fence", 3);
        plots(w, 28);
        overgrow(w, 0.6);
        return w;
    }

    /** 4: plastered chapel with copper roof and an onion dome on a tall tower. */
    static W onion() {
        W w = site(14);
        w.clearAbove(-11, -4, 11, 25);
        M plaster = (x, y, z) -> {
            double n = noise(x * 0.35 + z * 0.2, y * 0.35, 160);
            return n > 0.7 ? (roll(x, y, z, 161, 2) ? "mossy_cobblestone" : "cobblestone") : n > 0.6 ? "diorite" : roll(x, y, z, 162, 7) ? "smooth_quartz" : "calcite";
        };
        M frame = (x, y, z) -> roll(x, y, z, 163, 3) ? "tuff_bricks" : "polished_tuff";
        nave(w, 5, 0, 16, 7, (x, y, z) -> Math.abs(x) == 5 && (z == 0 || z == 16) ? frame.at(x, y, z) : plaster.at(x, y, z), frame, new String[]{"cyan_stained_glass"}, 4, 3, 5);
        int ridge = roof(w, 5, 0, 16, 8, "oxidized_cut_copper_stairs", "oxidized_cut_copper_slab", plaster, 0);
        interior(w, 0, 16, 5, ridge, 7, "chiseled_tuff_bricks");
        tower(w, 3, 20, 1, 21, (x, y, z) -> Math.abs(x) == 3 && Math.abs(z - 20) == 3 ? frame.at(x, y, z) : y % 7 == 0 ? "tuff_bricks" : plaster.at(x, y, z), null, 16, 19);
        w.set(0, 17, 20, "bell[attachment=ceiling]");
        w.fill(-4, 21, 16, 4, 21, 24, "polished_tuff");
        for (int x = -4; x <= 4; x++) for (int z = 16; z <= 24; z++) if (Math.abs(x) == 4 || z == 16 || z == 24) w.set(x, 22, z, "tuff_brick_wall");
        for (int x : new int[]{-4, 4}) for (int z : new int[]{16, 24}) w.set(x, 23, z, "soul_lantern");
        // Drum and onion dome
        for (int y = 22; y <= 24; y++) for (int x = -2; x <= 2; x++) for (int z = 18; z <= 22; z++) {
            boolean shell = Math.abs(x) == 2 || Math.abs(z - 20) == 2;
            w.set(x, y, z, shell ? (y == 23 && (x == 0 || z == 20) ? "cyan_stained_glass" : plaster.at(x, y, z)) : null);
        }
        double[] prof = {2.6, 3.3, 3.6, 3.5, 3.1, 2.5, 1.8, 1.1, 0.6};
        for (int i = 0; i < prof.length; i++)
            for (int x = -4; x <= 4; x++) for (int z = 16; z <= 24; z++) {
                double d = Math.hypot(x, z - 20);
                if (d <= prof[i] + 0.3 && d > prof[i] - 1.1) w.set(x, 25 + i, z, "oxidized_cut_copper");
            }
        finial(w, 0, 25 + prof.length, 20, "tuff_brick_wall", 2);
        door(w, 23, "tuff_brick_stairs");
        w.fill(-1, 1, 16, 1, 3, 17, null);
        for (int s : new int[]{-1, 1}) { w.set(2 * s, 3, 24, "soul_lantern"); w.set(2 * s, 2, 24, "tuff_brick_wall"); w.set(2 * s, 1, 24, "tuff_brick_wall"); }
        plots(w, 28);
        overgrow(w, 0.5);
        return w;
    }

    /** 5: brick basilica with a tile roof and a free-standing campanile beside it. */
    static W campanile() {
        W w = site(15);
        w.clearAbove(-11, -4, 15, 25);
        M brick = (x, y, z) -> y <= 2 ? ruinStone(x, y, z, 170) : switch (pick(x, y, z, 171, 10)) { case 0, 1, 2 -> "bricks"; case 3, 4 -> "mud_bricks"; case 5 -> "terracotta"; case 6 -> "granite"; case 7 -> "brown_terracotta"; default -> "bricks"; };
        nave(w, 5, 0, 18, 8, brick, null, new String[]{"orange_stained_glass", "yellow_stained_glass"}, 4, 4, 6);
        int ridge = roof(w, 5, 0, 18, 9, "brick_stairs", "brick_slab", brick, 8);
        // Facade: portal of polished granite and a round window
        for (int z = 18; z <= 19; z++) {
            w.fill(-2, 1, z, 2, 4, z, z == 19 ? "polished_granite" : null);
            w.fill(-1, 1, z, 1, 4, z, null);
            w.set(0, 5, z, z == 19 ? "chiseled_tuff_bricks" : null);
        }
        w.fill(-1, 1, 18, 1, 4, 18, null);
        for (int x = -2; x <= 2; x++) for (int y = 9; y <= 13; y++) { double d = Math.hypot(x, y - 11); if (d <= 1.5) w.set(x, y, 18, "orange_stained_glass"); else if (d <= 2.4) w.set(x, y, 18, "polished_granite"); }
        finial(w, 0, ridge + 1, 19, "granite_wall", 1);
        interior(w, 0, 18, 5, ridge, 8, "polished_granite");
        // Campanile at the east side, banded, open belfry, pyramid roof
        int cx = 11, cz = 12, half = 2;
        for (int y = 1; y <= 30; y++)
            for (int x = cx - half; x <= cx + half; x++)
                for (int z = cz - half; z <= cz + half; z++) {
                    boolean shell = Math.abs(x - cx) == half || Math.abs(z - cz) == half;
                    if (!shell) { w.set(x, y, z, null); continue; }
                    boolean corner = Math.abs(x - cx) == half && Math.abs(z - cz) == half;
                    boolean open = (y >= 25 && y <= 28 || y >= 18 && y <= 19 || y >= 11 && y <= 12) && !corner && (x == cx || z == cz || y >= 25);
                    w.set(x, y, z, open ? null : y % 6 == 0 || y == 30 ? "polished_granite" : corner ? "mud_bricks" : brick.at(x, y, z));
                }
        w.set(cx, 27, cz, "bell[attachment=ceiling]");
        w.fill(cx - 3, 31, cz - 3, cx + 3, 31, cz + 3, "polished_granite_slab");
        int top = spire(w, cx, cz, 2, 32, 2, "brick_stairs", "bricks");
        finial(w, cx, top, cz, "granite_wall", 1);
        for (int x : new int[]{cx - 3, cx + 3}) for (int z : new int[]{cz - 3, cz + 3}) w.set(x, 32, z, "soul_lantern");
        for (int s : new int[]{-1, 1}) { w.set(3 * s, 1, 20, "granite_wall"); w.set(3 * s, 2, 20, "soul_campfire"); }
        plots(w, 27);
        overgrow(w, 0.55);
        return w;
    }

    // ================= round 5: gothic =================

    static boolean oct(int x, int dz, double r) { return Math.abs(x) <= r && Math.abs(dz) <= r && Math.abs(x) + Math.abs(dz) <= r * 1.5 + 0.01; }
    static boolean faceCenter(int x, int dz) { return x == 0 || dz == 0 || Math.abs(x) == Math.abs(dz); }
    static String side(int s) { return s < 0 ? "west" : "east"; }
    static String inward(int s) { return s < 0 ? "east" : "west"; }

    /** Nave walls: thin piers, tall pointed windows between them, buttresses with pinnacles, optional flying buttresses. Open to the north (apse). */
    static void gNave(W w, int hw, int z0, int z1, int H, M m, M acc, String[] glass, int bay, boolean flying, boolean lanterns) {
        for (int y = 1; y <= H; y++)
            for (int x = -hw; x <= hw; x++)
                for (int z = z0; z <= z1; z++) {
                    boolean sideWall = Math.abs(x) == hw;
                    if (!sideWall && z != z1) { w.set(x, y, z, null); continue; }
                    if (!sideWall) { w.set(x, y, z, m.at(x, y, z)); continue; }
                    int off = (z - z0) % bay;
                    boolean pier = off == 0 || z == z1;
                    int top = off == bay / 2 ? H - 1 : H - 2;
                    if (pier) w.set(x, y, z, acc.at(x, y, z));
                    else if (y >= 3 && y <= top) w.set(x, y, z, glass[pick(x, y, z, 210, glass.length)]);
                    else w.set(x, y, z, y == 2 ? "stone_brick_slab[type=top]" : m.at(x, y, z));
                }
        for (int z = z0; z <= z1; z += bay)
            for (int s : new int[]{-1, 1}) {
                int x1 = s * (hw + 1);
                for (int y = 1; y <= H + 1; y++) w.set(x1, y, z, m.at(x1, y, z));
                w.set(x1, H + 2, z, "stone_brick_wall");
                w.set(s * (hw + 2), 1, z, "stone_brick_stairs[facing=" + inward(s) + "]");
                if (flying) {
                    int x2 = s * (hw + 3);
                    for (int y = 1; y <= H - 1; y++) w.set(x2, y, z, m.at(x2, y, z));
                    w.set(s * (hw + 2), H, z, "stone_brick_stairs[facing=" + side(s) + ",half=top]");
                    w.set(s * (hw + 2), H + 1, z, "stone_brick_stairs[facing=" + side(s) + "]");
                    w.set(x2, H, z, "chiseled_stone_bricks");
                    w.set(x2, H + 1, z, "stone_brick_wall");
                    w.set(x2, H + 2, z, "stone_brick_wall");
                    w.set(x2, H + 3, z, lanterns ? "soul_lantern" : "stone_brick_wall");
                    w.set(s * (hw + 4), 1, z, "stone_brick_stairs[facing=" + inward(s) + "]");
                } else {
                    w.set(x1, H + 3, z, "stone_brick_wall");
                    if (lanterns) w.set(x1, H + 4, z, "soul_lantern");
                }
            }
    }

    /** Half-octagon apse north of z0 with a window in every face and a steep pointed roof. */
    static void apse(W w, int r, int z0, int H, M m, M acc, String[] glass, String roofBlock, boolean lanterns) {
        int mm = (int) Math.floor(r * 1.5) - r;
        for (int x = -r - 2; x <= r + 2; x++)
            for (int dz = -r - 2; dz <= 0; dz++) {
                int z = z0 + dz;
                if (!oct(x, dz, r)) continue;
                boolean shell = !oct(x, dz, r - 1);
                boolean vertex = Math.abs(x) == r && Math.abs(dz) == mm || Math.abs(dz) == r && Math.abs(x) == mm;
                for (int y = 1; y <= H; y++) {
                    if (!shell) { w.set(x, y, z, null); continue; }
                    if (dz == 0) continue;
                    boolean win = !vertex && y >= 3 && y <= H - 1 && !(Math.abs(x) == r && dz > -mm);
                    w.set(x, y, z, vertex ? acc.at(x, y, z) : win ? glass[pick(x, y, z, 211, glass.length)] : m.at(x, y, z));
                }
                if (vertex) {
                    boolean onSide = Math.abs(x) == r;
                    int bx = onSide ? x + Integer.signum(x) : x, bz = onSide ? z : z - 1;
                    for (int y = 1; y <= H + 1; y++) w.set(bx, y, bz, m.at(bx, y, bz));
                    w.set(bx, H + 2, bz, "stone_brick_wall");
                    w.set(bx, H + 3, bz, lanterns ? "soul_lantern" : "stone_brick_wall");
                }
            }
        for (int k = 0; ; k++) {
            double rr = r + 0.6 - k * 0.55;
            if (rr < 0.4) { w.set(0, H + 1 + k, z0, "stone_brick_wall"); break; }
            for (int x = -r - 1; x <= r + 1; x++)
                for (int dz = -r - 1; dz <= 0; dz++)
                    if (oct(x, dz, rr) && !oct(x, dz, rr - 1.3)) w.set(x, H + 1 + k, z0 + dz, roofBlock);
        }
    }

    /** Steep roof: every step is two blocks high. Gables filled at both ends. Returns the ridge height. */
    static int steepRoof(W w, int hw, int z0, int z1, int y0, String solid, String stair, M gable) {
        int y = y0;
        for (int d = hw + 1; d >= 1; d--)
            for (int k = 0; k < 2; k++, y++) {
                for (int z = z0; z <= z1 + 1; z++)
                    for (int s : new int[]{-1, 1}) w.set(d * s, y, z, k == 0 ? solid : stair + "[facing=" + inward(s) + "]");
                for (int x = -d + 1; x <= d - 1; x++) { w.set(x, y, z0, gable.at(x, y, z0)); w.set(x, y, z1, gable.at(x, y, z1)); }
                for (int x = -d + 1; x <= d - 1; x++) for (int z = z0 + 1; z < z1; z++) w.set(x, y, z, null);
            }
        w.fill(0, y, z0, 0, y, z1 + 1, solid.replace("tiles", "tile").replace("bricks", "brick") + "_slab");
        return y;
    }

    /** Octagonal tower: belfry openings and windows in the middle of every face. */
    static void octTower(W w, int cx, int cz, int r, int y0, int y1, M m, String glass, int w0, int w1, int b0, int b1) {
        for (int y = y0; y <= y1; y++)
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    if (!oct(dx, dz, r)) continue;
                    int x = cx + dx, z = cz + dz;
                    if (oct(dx, dz, r - 1)) { w.set(x, y, z, null); continue; }
                    boolean fc = faceCenter(dx, dz);
                    w.set(x, y, z, fc && y >= b0 && y <= b1 ? null : fc && y >= w0 && y <= w1 ? glass : m.at(x, y, z));
                }
    }

    /** Octagonal spire; openwork = only ribs and every third ring, the rest open like tracery. Returns the tip y. */
    static int octSpire(W w, int cx, int cz, double r0, int y0, int height, String rib, String ring, boolean openwork) {
        for (int k = 0; k < height; k++) {
            double rr = r0 * (1 - k / (double) height) + 0.25;
            for (int dx = -(int) Math.ceil(r0); dx <= Math.ceil(r0); dx++)
                for (int dz = -(int) Math.ceil(r0); dz <= Math.ceil(r0); dz++) {
                    if (!oct(dx, dz, rr) || oct(dx, dz, rr - 1)) continue;
                    String v = openwork && k % 3 == 1 && faceCenter(dx, dz) && rr >= 1.3 && k < height - 3 ? null : ring;
                    w.set(cx + dx, y0 + k, cz + dz, v);
                }
        }
        int top = y0 + height;
        w.set(cx, top, cz, "stone_brick_wall");
        w.set(cx, top + 1, cz, "stone_brick_wall");
        w.set(cx - 1, top + 1, cz, "stone_brick_wall");
        w.set(cx + 1, top + 1, cz, "stone_brick_wall");
        w.set(cx, top + 2, cz, "stone_brick_wall");
        w.set(cx, top + 3, cz, "soul_lantern");
        return top + 3;
    }

    static void pinnaclesAround(W w, int cx, int cz, int r, int y, boolean lanterns) {
        int mm = (int) Math.floor(r * 1.5) - r;
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) for (int[] v : new int[][]{{r, mm}, {mm, r}}) {
            int x = cx + sx * v[0], z = cz + sz * v[1];
            w.set(x, y, z, "chiseled_stone_bricks");
            w.set(x, y + 1, z, "stone_brick_wall");
            w.set(x, y + 2, z, lanterns && v[0] == r ? "soul_lantern" : "stone_brick_wall");
        }
    }

    static void cornerPinnacles(W w, int cx, int cz, int h, int y, boolean lanterns) {
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            int x = cx + sx * h, z = cz + sz * h;
            w.set(x, y, z, "chiseled_stone_bricks");
            w.set(x, y + 1, z, "stone_brick_wall");
            w.set(x, y + 2, z, lanterns ? "soul_lantern" : "stone_brick_wall");
        }
    }

    static void rose(W w, int cy, int z, double R, String[] glass, String ring) {
        int Ri = (int) Math.ceil(R);
        for (int x = -Ri; x <= Ri; x++)
            for (int y = cy - Ri; y <= cy + Ri; y++) {
                double d = Math.hypot(x, y - cy);
                if (d > R) continue;
                boolean spoke = (x == 0 || y == cy || Math.abs(x) == Math.abs(y - cy)) && d > 0.9;
                w.set(x, y, z, d > R - 1 ? ring : d <= 0.9 ? ring : spoke ? "stone_brick_wall" : glass[pick(x, y, z, 212, glass.length)]);
            }
    }

    static void portal(W w, int z, M acc) {
        w.fill(-1, 1, z, 1, 4, z, null);
        w.set(0, 5, z, null);
        w.set(-1, 5, z, "stone_brick_stairs[facing=west,half=top]");
        w.set(1, 5, z, "stone_brick_stairs[facing=east,half=top]");
        for (int s : new int[]{-1, 1}) {
            for (int y = 1; y <= 4; y++) w.set(2 * s, y, z + 1, acc.at(2 * s, y, z + 1));
            w.set(2 * s, 5, z + 1, "stone_brick_stairs[facing=" + side(s) + ",half=top]");
            w.set(s, 6, z + 1, "stone_brick_stairs[facing=" + side(s) + ",half=top]");
        }
        w.set(0, 7, z + 1, "chiseled_stone_bricks");
        w.set(0, 8, z + 1, "stone_brick_wall");
        w.hang(0, z + 1, 6, 4);
        w.fill(-2, 0, z + 1, 2, 0, z + 3, "stone_bricks");
    }

    static void gInterior(W w, int z0, int z1, int hw, int H) {
        w.fill(-3, 1, z0 - 3, 3, 5, z0 - 3, "chiseled_stone_bricks");
        frameWall(w, z0 - 2, 3);
        altar(w, z0, "chiseled_stone_bricks");
        for (int z = z0 + 3; z <= z1 - 2; z += 2) for (int x = -hw + 1; x <= hw - 1; x++) if (Math.abs(x) >= 2) w.set(x, 1, z, "dark_oak_stairs[facing=south]");
        w.hang(0, z0 + 2, H + 6, H - 2);
        w.hang(0, z1 - 2, H + 6, H - 2);
    }

    static final String[] JEWEL = {"purple_stained_glass", "blue_stained_glass", "red_stained_glass", "blue_stained_glass", "magenta_stained_glass"};

    /** A: west tower, square below, octagonal above, openwork spire; flying buttresses, apse. */
    static W gothicA() {
        W w = site(21);
        w.clearAbove(-12, -9, 12, 26);
        M m = (x, y, z) -> ruinStone(x, y, z, 200);
        M acc = (x, y, z) -> roll(x, y, z, 201, 3) ? "tuff_bricks" : "polished_tuff";
        int H = 10, hw = 5, z0 = 2, z1 = 17;
        gNave(w, hw, z0, z1, H, m, acc, JEWEL, 4, true, true);
        apse(w, hw, z0, H, m, acc, JEWEL, "deepslate_tiles", true);
        steepRoof(w, hw, z0, z1, H + 1, "deepslate_tiles", "deepslate_tile_stairs", m);
        gInterior(w, z0, z1, hw, H);
        tower(w, 3, 21, 1, 14, m, "tuff_bricks", 99, 0);
        for (int y = 7; y <= 11; y++) w.set(0, y, 24, y == 11 ? "chiseled_stone_bricks" : "purple_stained_glass");
        for (int s : new int[]{-1, 1}) for (int z : new int[]{18, 24}) { for (int y = 1; y <= 12; y++) w.set(4 * s, y, z, m.at(4 * s, y, z)); w.set(4 * s, 13, z, "stone_brick_wall"); w.set(4 * s, 14, z, "stone_brick_wall"); }
        portal(w, 24, acc);
        w.fill(-1, 1, 17, 1, 3, 18, null);
        w.fill(-3, 15, 18, 3, 15, 24, "stone_bricks");
        octTower(w, 0, 21, 3, 16, 26, m, "blue_stained_glass", 17, 20, 22, 25);
        w.set(0, 23, 21, "bell[attachment=ceiling]");
        cornerPinnacles(w, 0, 21, 3, 16, true);
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) if (oct(dx, dz, 4)) w.set(dx, 27, 21 + dz, oct(dx, dz, 3) ? "stone_bricks" : "stone_brick_slab");
        pinnaclesAround(w, 0, 21, 4, 28, true);
        octSpire(w, 0, 21, 3, 28, 14, "stone_brick_wall", "stone_bricks", true);
        plots(w, 28);
        overgrow(w, 0.3);
        return w;
    }

    static W gothicDark() {
        W w = site(21);
        w.clearAbove(-12, -9, 12, 26);
        M m = (x, y, z) -> switch (pick(x, y, z, 240, 10)) { case 0, 1 -> "cracked_deepslate_bricks"; case 2 -> "deepslate_tiles"; case 3 -> "polished_blackstone_bricks"; case 4 -> "mossy_cobblestone"; default -> "deepslate_bricks"; };
        M acc = (x, y, z) -> "polished_deepslate";
        String[] SOULGLASS = {"cyan_stained_glass", "light_blue_stained_glass", "blue_stained_glass", "cyan_stained_glass"};
        int H = 10, hw = 5, z0 = 2, z1 = 17;
        gNave(w, hw, z0, z1, H, m, acc, SOULGLASS, 4, true, true);
        apse(w, hw, z0, H, m, acc, SOULGLASS, "polished_blackstone", true);
        steepRoof(w, hw, z0, z1, H + 1, "polished_blackstone", "polished_blackstone_brick_stairs", m);
        gInterior(w, z0, z1, hw, H);
        tower(w, 3, 21, 1, 14, m, "polished_deepslate", 99, 0);
        for (int y = 7; y <= 11; y++) w.set(0, y, 24, y == 11 ? "chiseled_stone_bricks" : "cyan_stained_glass");
        for (int s : new int[]{-1, 1}) for (int z : new int[]{18, 24}) { for (int y = 1; y <= 12; y++) w.set(4 * s, y, z, m.at(4 * s, y, z)); w.set(4 * s, 13, z, "stone_brick_wall"); w.set(4 * s, 14, z, "stone_brick_wall"); }
        portal(w, 24, acc);
        w.fill(-1, 1, 17, 1, 3, 18, null);
        w.fill(-3, 15, 18, 3, 15, 24, "polished_deepslate");
        octTower(w, 0, 21, 3, 16, 26, m, "cyan_stained_glass", 17, 20, 22, 25);
        w.set(0, 23, 21, "bell[attachment=ceiling]");
        cornerPinnacles(w, 0, 21, 3, 16, true);
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) if (oct(dx, dz, 4)) w.set(dx, 27, 21 + dz, oct(dx, dz, 3) ? "polished_deepslate" : "polished_blackstone_slab");
        pinnaclesAround(w, 0, 21, 4, 28, true);
        octSpire(w, 0, 21, 3, 28, 14, "stone_brick_wall", "deepslate_tiles", true);
        plots(w, 28);
        overgrow(w, 0.3);
        return w;
    }

    /** B: twin towers with openwork spires, rose window between them. */
    static W gothicB() {
        W w = site(22);
        w.clearAbove(-12, -9, 12, 26);
        M m = (x, y, z) -> switch (pick(x, y, z, 220, 10)) { case 0, 1 -> "calcite"; case 2 -> "polished_andesite"; case 3 -> "cracked_stone_bricks"; case 4 -> "mossy_stone_bricks"; default -> "stone_bricks"; };
        M acc = (x, y, z) -> "calcite";
        int H = 11, hw = 5, z0 = 2, z1 = 17;
        gNave(w, hw, z0, z1, H, m, acc, JEWEL, 4, true, true);
        apse(w, hw, z0, H, m, acc, JEWEL, "deepslate_tiles", true);
        steepRoof(w, hw, z0, z1, H + 1, "deepslate_tiles", "deepslate_tile_stairs", m);
        gInterior(w, z0, z1, hw, H);
        for (int s : new int[]{-1, 1}) {
            int cx = 5 * s;
            for (int y = 1; y <= 17; y++) for (int dx = -2; dx <= 2; dx++) for (int z = 17; z <= 21; z++) {
                boolean shell = Math.abs(dx) == 2 || z == 17 || z == 21;
                boolean win = (dx == 0 && z == 21 || Math.abs(dx) == 2 && z == 19 && dx * s > 0) && (y >= 6 && y <= 10 || y >= 13 && y <= 16);
                w.set(cx + dx, y, z, !shell ? null : win ? JEWEL[pick(cx, y, z, 221, 5)] : Math.abs(dx) == 2 && (z == 17 || z == 21) ? "calcite" : m.at(cx + dx, y, z));
            }
            for (int dx = -2; dx <= 2; dx++) for (int z = 17; z <= 21; z++) w.set(cx + dx, 18, z, "stone_bricks");
            cornerPinnacles(w, cx, 19, 2, 19, false);
            octTower(w, cx, 19, 2, 19, 25, m, "blue_stained_glass", 99, 0, 21, 24);
            octSpire(w, cx, 19, 2, 26, 11, "stone_brick_wall", "calcite", true);
        }
        // Facade between the towers: rose window, portal, gable pinnacle
        for (int x = -2; x <= 2; x++) for (int y = 1; y <= H + 6; y++) w.set(x, y, 18, m.at(x, y, 18));
        rose(w, 12, 18, 2.9, JEWEL, "chiseled_stone_bricks");
        portal(w, 18, acc);
        w.fill(-1, 1, 17, 1, 4, 17, null);
        for (int x = -2; x <= 2; x++) w.set(x, H + 7, 18, "stone_brick_wall");
        w.set(0, H + 8, 18, "soul_lantern");
        plots(w, 27);
        overgrow(w, 0.3);
        return w;
    }

    /** C: the glass chapel: walls almost all window, slender flèche on the ridge, corner turrets at the facade. */
    static W gothicC() {
        W w = site(23);
        w.clearAbove(-12, -9, 12, 26);
        M m = (x, y, z) -> roll(x, y, z, 230, 6) ? "stone_bricks" : roll(x, y, z, 231, 5) ? "mossy_stone_bricks" : "calcite";
        M acc = (x, y, z) -> "quartz_pillar";
        String[] glass = {"blue_stained_glass", "red_stained_glass", "purple_stained_glass", "blue_stained_glass", "yellow_stained_glass", "magenta_stained_glass"};
        int H = 14, hw = 5, z0 = 3, z1 = 18;
        gNave(w, hw, z0, z1, H, m, acc, glass, 3, false, true);
        apse(w, hw, z0, H, m, acc, glass, "deepslate_tiles", true);
        int ridge = steepRoof(w, hw, z0, z1, H + 1, "deepslate_tiles", "deepslate_tile_stairs", m);
        gInterior(w, z0, z1, hw, H);
        rose(w, H - 4, z1, 3.6, glass, "chiseled_stone_bricks");
        portal(w, z1, acc);
        for (int s : new int[]{-1, 1}) {
            octTower(w, 6 * s, z1 + 1, 1, 1, H + 5, m, glass[0], H - 2, H, 99, 0);
            octSpire(w, 6 * s, z1 + 1, 1.4, H + 6, 6, "stone_brick_wall", "calcite", false);
        }
        // Flèche
        int fz = 11;
        octTower(w, 0, fz, 2, ridge - 3, ridge + 4, (x, y, z) -> "calcite", "blue_stained_glass", 99, 0, ridge + 1, ridge + 3);
        cornerPinnacles(w, 0, fz, 2, ridge + 5, true);
        octSpire(w, 0, fz, 2, ridge + 5, 12, "stone_brick_wall", "calcite", true);
        plots(w, 27);
        overgrow(w, 0.25);
        return w;
    }

    /** D: dark gothic in deepslate and blackstone, soul-blue glass, octagonal crossing tower with a crown of lanterns. */
    static W gothicD() {
        W w = site(24);
        w.clearAbove(-12, -9, 12, 26);
        M m = (x, y, z) -> switch (pick(x, y, z, 240, 10)) { case 0, 1 -> "cracked_deepslate_bricks"; case 2 -> "deepslate_tiles"; case 3 -> "polished_blackstone_bricks"; case 4 -> "mossy_cobblestone"; default -> "deepslate_bricks"; };
        M acc = (x, y, z) -> "polished_deepslate";
        String[] glass = {"cyan_stained_glass", "light_blue_stained_glass", "blue_stained_glass", "cyan_stained_glass"};
        int H = 11, hw = 5, z0 = 2, z1 = 18;
        gNave(w, hw, z0, z1, H, m, acc, glass, 4, true, true);
        apse(w, hw, z0, H, m, acc, glass, "deepslate_tiles", true);
        int ridge = steepRoof(w, hw, z0, z1, H + 1, "polished_blackstone", "polished_blackstone_brick_stairs", m);
        gInterior(w, z0, z1, hw, H);
        rose(w, H - 3, z1, 2.9, glass, "chiseled_deepslate");
        portal(w, z1, acc);
        for (int s : new int[]{-1, 1}) {
            octTower(w, 6 * s, z1, 1, 1, H + 8, m, "cyan_stained_glass", H, H + 3, 99, 0);
            octSpire(w, 6 * s, z1, 1.4, H + 9, 7, "stone_brick_wall", "deepslate_tiles", false);
        }
        // Crossing tower rising out of the roof
        int cz = 10;
        octTower(w, 0, cz, 3, H + 1, ridge + 7, m, "cyan_stained_glass", ridge - 2, ridge + 1, ridge + 3, ridge + 6);
        w.set(0, ridge + 5, cz, "bell[attachment=ceiling]");
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) if (oct(dx, dz, 4) && !oct(dx, dz, 3)) w.set(dx, ridge + 8, cz + dz, "polished_blackstone_wall");
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) if (oct(dx, dz, 3)) w.set(dx, ridge + 8, cz + dz, "polished_deepslate");
        pinnaclesAround(w, 0, cz, 4, ridge + 9, true);
        octSpire(w, 0, cz, 3, ridge + 9, 13, "stone_brick_wall", "deepslate_tiles", false);
        plots(w, 27);
        overgrow(w, 0.3);
        return w;
    }

    /** The world turned 180 degrees about the vertical axis, so the renderer (which only draws east, south and top faces) shows the back. */
    static W turned(W w) {
        W t = new W();
        Map<String, String> flip = Map.of("north", "south", "south", "north", "east", "west", "west", "east");
        w.m.forEach((p, b) -> {
            String v = b;
            int i = b.indexOf('[');
            if (i >= 0) {
                StringBuilder sb = new StringBuilder(b.substring(0, i + 1));
                String[] kvs = b.substring(i + 1, b.length() - 1).split(",");
                for (int k = 0; k < kvs.length; k++) {
                    String[] a = kvs[k].split("=");
                    String key = flip.getOrDefault(a[0], a[0]), val = a[0].equals("facing") ? flip.getOrDefault(a[1], a[1]) : a[1];
                    sb.append(k > 0 ? "," : "").append(key).append('=').append(val);
                }
                v = sb.append(']').toString();
            }
            t.m.put(new Pos(-p.x(), p.y(), -p.z()), v);
        });
        for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) if (W.in(-x, -z)) t.h[-x - X0][-z - Z0] = w.H(x, z);
        for (Pos p : w.plots) t.plots.add(new Pos(-p.x(), p.y(), -p.z()));
        return t;
    }

    static void runGothic(File out) throws Exception {
        List<V> vs = List.of(
                new V("1-westturm", "1 · Gotische Kapelle mit Westturm",
                        "Strebebögen mit Fialen und Soul Lanterns, hohe Spitzbogenfenster in jedem Joch, Polygonchor.\nTurm unten viereckig, oben achteckig, mit Maßwerk im Helm, rund 45 Blöcke hoch.", EnchantedChapels::gothicA),
                new V("2-doppelturm", "2 · Doppelturmfassade",
                        "Zwei Türme mit achteckigen Glockenstuben und spitzen Helmen, dazwischen die Rosette.\nHeller Stein mit Calcite, Strebebögen und Polygonchor.", EnchantedChapels::gothicB),
                new V("3-glaskapelle", "3 · Glaskapelle",
                        "Die Wände sind fast nur Fenster zwischen schlanken Quartz-Pfeilern, große Rosette über dem Portal.\nAuf dem Dachfirst ein schlanker Dachreiter mit hoher Spitze, dazu zwei Ecktürmchen.", EnchantedChapels::gothicC),
                new V("4-dunkle-gotik", "4 · Dunkle Gotik",
                        "Deepslate und Blackstone, Fenster in Soul-Blau, Strebebögen mit Soul Lanterns.\nAchteckiger Vierungsturm mit Laternenkranz und Helm, zwei schlanke Fassadentürmchen.", EnchantedChapels::gothicD));
        OVERVIEW = "Verwunschene Kapelle · mehr Gotik";
        List<BufferedImage> imgs = new ArrayList<>();
        for (V v : vs) {
            W w = v.build().get();
            camera(45, 35.264);
            ImageIO.write(render(w, v.title() + " – Gesamtansicht", v.sub(), new int[]{X0, X1, Z0, Z1}, 16), "png", new File(out, v.key() + "-a-gesamt.png"));
            camera(24, 27);
            BufferedImage near = render(w, v.title() + " – Kapelle und Friedhof", v.sub(), new int[]{-19, 19, -12, 46}, 25);
            ImageIO.write(near, "png", new File(out, v.key() + "-b-nah.png"));
            imgs.add(near);
            System.out.println("wrote " + v.key());
        }
        ImageIO.write(overview(imgs, vs, "Weg, Friedhofsmauer und Torbogen wie bisher. Strebebögen, Spitzbogenfenster, Polygonchor, achteckige Türme."), "png", new File(out, "0-uebersicht.png"));
        System.out.println("missing textures: " + MISSING);
    }

    // ================= rendering =================

    record Box(double x1, double y1, double z1, double x2, double y2, double z2, String block, Pos p, int kind, float alpha) {}
    static final int CUBE = 0, SPRITE = 1, GLOW = 2, FRAME = 3, GHOST = 4, FLY = 5;

    static boolean isFull(String b) {
        String i = id(b);
        return !(i.endsWith("_stairs") || i.endsWith("_slab") || i.endsWith("_wall") || i.endsWith("_fence") || i.endsWith("_carpet") || i.endsWith("leaves")
                || i.contains("glass") || i.endsWith("lantern") || i.endsWith("chain") || i.endsWith("vine") || i.endsWith("vines") || i.endsWith("vines_lit")
                || i.endsWith("campfire") || i.endsWith("candle") || i.endsWith("skull") || i.endsWith("bell") || i.endsWith("water") || i.endsWith("lily_pad")
                || i.endsWith("leaf_litter") || SPRITES.contains(i.replace("minecraft:", "")));
    }

    static final Set<String> SPRITES = Set.of("short_grass", "fern", "tall_grass", "large_fern", "bush", "firefly_bush", "lily_of_the_valley", "azure_bluet", "oxeye_daisy",
            "cornflower", "allium", "brown_mushroom", "red_mushroom", "sweet_berry_bush", "cave_vines", "cave_vines_lit", "vine");

    static String id(String b) { return b.replaceAll("\\[.*", ""); }

    static Map<String, String> states(String block) {
        Map<String, String> m = new HashMap<>();
        int i = block.indexOf('[');
        if (i < 0) return m;
        for (String kv : block.substring(i + 1, block.length() - 1).split(",")) { String[] a = kv.split("="); m.put(a[0], a[1]); }
        return m;
    }

    static List<Box> shape(Pos p, String block) {
        double x = p.x(), y = p.y(), z = p.z();
        String id = id(block).replace("minecraft:", "");
        Map<String, String> st = states(block);
        List<Box> l = new ArrayList<>();
        java.util.function.Consumer<double[]> add = a -> l.add(new Box(a[0], a[1], a[2], a[3], a[4], a[5], block, p, CUBE, 1));
        if (id.equals("vine") && !st.isEmpty()) {
            if ("true".equals(st.get("west"))) add.accept(new double[]{x, y, z, x + .06, y + 1, z + 1});
            else if ("true".equals(st.get("east"))) add.accept(new double[]{x + .94, y, z, x + 1, y + 1, z + 1});
            else if ("true".equals(st.get("north"))) add.accept(new double[]{x, y, z, x + 1, y + 1, z + .06});
            else add.accept(new double[]{x, y, z + .94, x + 1, y + 1, z + 1});
            return l;
        }
        if (SPRITES.contains(id)) { l.add(new Box(x, y, z, x + 1, y + 1, z + 1, block, p, SPRITE, 1)); return l; }
        if (id.endsWith("_stairs")) {
            boolean top = "top".equals(st.get("half"));
            double sy = top ? y + .5 : y, hy = top ? y : y + .5;
            add.accept(new double[]{x, sy, z, x + 1, sy + .5, z + 1});
            switch (st.getOrDefault("facing", "north")) {
                case "north" -> add.accept(new double[]{x, hy, z, x + 1, hy + .5, z + .5});
                case "south" -> add.accept(new double[]{x, hy, z + .5, x + 1, hy + .5, z + 1});
                case "west" -> add.accept(new double[]{x, hy, z, x + .5, hy + .5, z + 1});
                default -> add.accept(new double[]{x + .5, hy, z, x + 1, hy + .5, z + 1});
            }
            return l;
        }
        if (id.endsWith("_slab")) { add.accept("top".equals(st.get("type")) ? new double[]{x, y + .5, z, x + 1, y + 1, z + 1} : new double[]{x, y, z, x + 1, y + .5, z + 1}); return l; }
        if (id.endsWith("_carpet") || id.equals("leaf_litter")) { add.accept(new double[]{x, y, z, x + 1, y + .07, z + 1}); return l; }
        if (id.equals("lily_pad")) { add.accept(new double[]{x + .1, y, z + .1, x + .9, y + .03, z + .9}); return l; }
        if (id.equals("water")) { add.accept(new double[]{x, y, z, x + 1, y + .85, z + 1}); return l; }
        if (id.endsWith("_wall")) { add.accept(new double[]{x + .25, y, z + .25, x + .75, y + 1, z + .75}); return l; }
        if (id.endsWith("lantern")) { double o = "true".equals(st.get("hanging")) ? .15 : 0; add.accept(new double[]{x + .3, y + o, z + .3, x + .7, y + o + .55, z + .7}); return l; }
        if (id.endsWith("chain")) { add.accept(new double[]{x + .44, y, z + .44, x + .56, y + 1, z + .56}); return l; }
        if (id.endsWith("campfire")) { add.accept(new double[]{x + .05, y, z + .05, x + .95, y + .4, z + .95}); return l; }
        if (id.endsWith("candle")) { add.accept(new double[]{x + .3, y, z + .3, x + .7, y + .45, z + .7}); return l; }
        if (id.endsWith("skull")) { add.accept(new double[]{x + .25, y, z + .25, x + .75, y + .5, z + .75}); return l; }
        if (id.equals("bell")) { add.accept(new double[]{x + .25, y + .1, z + .25, x + .75, y + .8, z + .75}); return l; }
        add.accept(new double[]{x, y, z, x + 1, y + 1, z + 1});
        return l;
    }

    // ---- textures ----

    static final Map<String, BufferedImage> TEXCACHE = new HashMap<>();
    static final Set<String> MISSING = new TreeSet<>();
    static final int GRASS = 0x5f8f3c, FOLIAGE = 0x4c8a2c, WATER = 0x35587f, DRY = 0xa9773c;

    static BufferedImage load(String name) {
        return cached("f:" + name, k -> {
            File f = new File(TEX, name + ".png");
            if (!f.exists()) return null;
            try {
                BufferedImage i = ImageIO.read(f);
                BufferedImage c = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = c.createGraphics();
                g.drawImage(i, 0, 0, 16, 16, 0, 0, i.getWidth(), i.getWidth(), null);
                g.dispose();
                return c;
            } catch (Exception e) { return null; }
        });
    }

    static BufferedImage cached(String k, java.util.function.Function<String, BufferedImage> f) {
        if (TEXCACHE.containsKey(k)) return TEXCACHE.get(k);
        BufferedImage v = f.apply(k);
        TEXCACHE.put(k, v);
        return v;
    }

    static BufferedImage cachedDark(String k, java.util.function.Function<String, BufferedImage> f) {
        BufferedImage v = DARK.get(k);
        if (v == null) { v = f.apply(k); DARK.put(k, v); }
        return v;
    }

    static BufferedImage tint(BufferedImage src, int rgb) {
        BufferedImage o = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int tr = rgb >> 16 & 255, tg = rgb >> 8 & 255, tb = rgb & 255;
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
            int c = src.getRGB(x, y), a = c >>> 24;
            o.setRGB(x, y, a << 24 | ((c >> 16 & 255) * tr / 255) << 16 | ((c >> 8 & 255) * tg / 255) << 8 | (c & 255) * tb / 255);
        }
        return o;
    }

    static int tintFor(String name) {
        if (name.startsWith("grass_block") || name.startsWith("short_grass") || name.startsWith("tall_grass") || name.contains("fern") || name.equals("bush")) return GRASS;
        if (name.equals("oak_leaves") || name.equals("dark_oak_leaves") || name.equals("vine") || name.equals("lily_pad")) return name.equals("lily_pad") ? 0x2f7a30 : FOLIAGE;
        if (name.startsWith("water")) return WATER;
        if (name.equals("leaf_litter")) return DRY;
        return -1;
    }

    static BufferedImage tex(String name) {
        return cached("t:" + name, k -> {
            BufferedImage i = load(name);
            if (i == null) return null;
            int t = tintFor(name);
            return t < 0 ? i : tint(i, t);
        });
    }

    static BufferedImage grassSide() {
        return cached("grass_side", k -> {
            BufferedImage base = load("grass_block_side"), ov = tex("grass_block_side_overlay");
            BufferedImage o = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = o.createGraphics();
            g.drawImage(base, 0, 0, null);
            if (ov != null) g.drawImage(ov, 0, 0, null);
            g.dispose();
            return o;
        });
    }

    static final Set<String> WOODS = Set.of("oak", "spruce", "birch", "dark_oak", "jungle", "acacia", "mangrove", "cherry", "pale_oak");

    static BufferedImage faceTex(String block, boolean top) {
        String n = id(block).replace("minecraft:", "");
        Map<String, String> st = states(block);
        if (n.equals("grass_block")) return top ? tex("grass_block_top") : grassSide();
        if (n.equals("water")) return tex("water_still");
        if (n.equals("cave_vines") || n.equals("cave_vines_lit")) return tex(n.equals("cave_vines_lit") ? "cave_vines_lit" : "cave_vines");
        if (n.equals("tall_grass") || n.equals("large_fern")) return tex(n + ("upper".equals(st.get("half")) ? "_top" : "_bottom"));
        if (n.equals("sweet_berry_bush")) return tex("sweet_berry_bush_stage3");
        if (n.endsWith("_log")) {
            boolean axisX = "x".equals(st.get("axis"));
            return tex(top && !axisX ? n + "_top" : n);
        }
        if (n.equals("quartz_pillar")) return tex(top ? "quartz_pillar_top" : "quartz_pillar_side");
        if (n.equals("smooth_quartz")) return tex("quartz_block_bottom");
        if (n.equals("smooth_sandstone") || n.equals("smooth_sandstone_slab")) return tex("sandstone_top");
        if (n.equals("sandstone") || n.equals("sandstone_slab") || n.equals("sandstone_stairs")) return tex(top ? "sandstone_top" : "sandstone");
        if (n.startsWith("cut_sandstone") || n.equals("chiseled_sandstone")) return tex(top ? "sandstone_top" : n.startsWith("cut") ? "cut_sandstone" : "chiseled_sandstone");
        if (n.equals("podzol") || n.equals("dirt_path")) return tex(n + (top ? "_top" : "_side"));
        if (n.equals("moss_carpet")) return tex("moss_block");
        if (n.equals("chiseled_tuff_bricks")) return tex(top ? "chiseled_tuff_bricks_top" : "chiseled_tuff_bricks");
        if (n.equals("deepslate_tile_slab")) return tex("deepslate_tiles");
        String b = n;
        for (String suf : new String[]{"_stairs", "_slab", "_wall", "_fence"}) if (b.endsWith(suf)) { b = b.substring(0, b.length() - suf.length()); break; }
        if (b.endsWith("brick") || b.endsWith("tile")) b += "s";
        if (WOODS.contains(b)) b += "_planks";
        if (b.equals("oxidized_cut_copper")) b = "oxidized_cut_copper";
        for (String c : top ? new String[]{b + "_top", b, b + "_side"} : new String[]{b + "_side", b, b + "_top"}) {
            BufferedImage i = tex(c);
            if (i != null) return i;
        }
        MISSING.add(n);
        return null;
    }

    static Color flat(String block) {
        String i = id(block).replace("minecraft:", "");
        if (i.contains("soul_lantern") || i.contains("soul_campfire")) return SOUL;
        if (i.contains("chain")) return new Color(0x5a5c60);
        if (i.contains("candle")) return new Color(0xe8d7a6);
        if (i.contains("skull")) return new Color(0xc9c6bb);
        if (i.contains("bell")) return new Color(0xd9a93a);
        return new Color(0x808080);
    }

    static boolean usesFlat(String block) {
        String i = id(block);
        return i.endsWith("lantern") || i.endsWith("chain") || i.endsWith("candle") || i.endsWith("skull") || i.endsWith("bell") || i.endsWith("campfire");
    }

    static boolean isLight(String b) { String i = id(b); return i.endsWith("soul_lantern") || i.endsWith("soul_campfire") || i.endsWith("cave_vines_lit") || i.endsWith("candle"); }

    // ---- drawing ----

    static double S = 16, YAW = 45, PITCH = 35.264;
    static double[] R = new double[3], U = new double[3], VIEW = new double[3];

    static void camera(double yaw, double pitch) {
        YAW = yaw; PITCH = pitch;
        double a = Math.toRadians(yaw), p = Math.toRadians(pitch);
        R = new double[]{Math.cos(a), 0, -Math.sin(a)};
        U = new double[]{-Math.sin(a) * Math.sin(p), Math.cos(p), -Math.cos(a) * Math.sin(p)};
        VIEW = new double[]{Math.sin(a) * Math.cos(p), Math.sin(p), Math.cos(a) * Math.cos(p)};
    }

    static BufferedImage render(W w, String title, String sub, int[] win, double scale) {
        S = scale;
        Map<Pos, String> world = new HashMap<>();
        w.m.forEach((p, b) -> { if (p.x() >= win[0] && p.x() <= win[1] && p.z() >= win[2] && p.z() <= win[3]) world.put(p, b); });
        int[][] cover = new int[X1 - X0 + 1][Z1 - Z0 + 1];
        for (int[] r : cover) Arrays.fill(r, -99);
        world.forEach((p, b) -> {
            if (!W.in(p.x(), p.z())) return;
            String i = id(b);
            boolean blocks = isFull(b) || i.contains("leaves") || i.endsWith("_stairs") || i.endsWith("_slab");
            if (blocks) cover[p.x() - X0][p.z() - Z0] = Math.max(cover[p.x() - X0][p.z() - Z0], p.y());
        });
        List<Box> boxes = new ArrayList<>();
        world.forEach((p, b) -> {
            // Hidden if all faces we can see (top, east, south) are covered by full blocks
            if (isFull(b) && full(world, p.x(), p.y() + 1, p.z()) && full(world, p.x() + 1, p.y(), p.z()) && full(world, p.x(), p.y(), p.z() + 1)) return;
            boxes.addAll(shape(p, b));
            if (isLight(b)) boxes.add(new Box(p.x(), p.y(), p.z(), p.x() + 1, p.y() + 1, p.z() + 1, b, p, GLOW, 0));
            if (id(b).endsWith("firefly_bush"))
                for (int k = 0; k < 2; k++)
                    boxes.add(new Box(p.x() + rnd(p.x(), p.z() + k, 70) * 1.6 - .3, p.y() + 1 + rnd(p.x() + k, p.z(), 71) * 1.8, p.z() + rnd(p.z(), p.x() - k, 72) * 1.6 - .3,
                            0, 0, 0, b, p, FLY, 0));
        });
        for (Pos f : w.frames) if (world.containsKey(new Pos(f.x(), 0, f.z())) || true) boxes.add(new Box(f.x() + .1, f.y() + .1, f.z(), f.x() + .9, f.y() + .9, f.z() + .07, "frame", f, FRAME, 1));
        for (Pos p : w.plots) {
            if (p.z() > win[3] || p.z() < win[2]) continue;
            for (int y = 0; y < 3; y++) boxes.add(new Box(p.x(), p.y() + y, p.z(), p.x() + 1, p.y() + y + 1, p.z() + 1, "ghost", p, GHOST, 1));
            for (int dx : new int[]{-1, 1}) boxes.add(new Box(p.x() + dx, p.y() + 1, p.z(), p.x() + dx + 1, p.y() + 2, p.z() + 1, "ghost", p, GHOST, 1));
        }
        boxes.sort(Comparator.comparingDouble(b -> b.kind == FLY ? (b.x1 * VIEW[0] + b.y1 * VIEW[1] + b.z1 * VIEW[2]) * 2 + 1 : (b.x1 + b.x2) * VIEW[0] + (b.y1 + b.y2) * VIEW[1] + (b.z1 + b.z2) * VIEW[2]));

        double minX = Double.MAX_VALUE, maxX = -minX, minY = minX, maxY = -minX;
        for (Box b : boxes) {
            if (b.kind == FLY) continue;
            for (double[] v : new double[][]{{b.x1, b.y2, b.z1}, {b.x2, b.y1, b.z2}, {b.x1, b.y1, b.z2}, {b.x2, b.y2, b.z1}, {b.x1, b.y2, b.z2}, {b.x2, b.y2, b.z2}}) {
                double[] q = pr(v[0], v[1], v[2], 0, 0);
                minX = Math.min(minX, q[0]); maxX = Math.max(maxX, q[0]); minY = Math.min(minY, q[1]); maxY = Math.max(maxY, q[1]);
            }
        }
        int pad = 50, head = 150;
        int wd = (int) (maxX - minX) + 2 * pad, ht = (int) (maxY - minY) + head + pad;
        BufferedImage img = new BufferedImage(wd, ht, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setPaint(new GradientPaint(0, 0, new Color(0x1d1b2c), 0, ht, new Color(0x2c3a3c)));
        g.fillRect(0, 0, wd, ht);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        double ox = pad - minX, oy = head - minY;
        for (Box b : boxes) draw(g, b, world, cover, ox, oy);
        // Dusk over everything, then the lights on top again (screen-space glow)
        g.setColor(new Color(10, 14, 30, 34));
        g.fillRect(0, head - 20, wd, ht);
        for (Box b : boxes) if (b.kind == GLOW || b.kind == FLY) glow(g, b, ox, oy);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(TEXT);
        g.setFont(TITLE);
        g.drawString(title, 56, 78);
        g.setColor(MUTED);
        g.setFont(BODY);
        int ly = 114;
        for (String line : sub.split("\n")) { g.drawString(line, 56, ly); ly += 28; }
        g.dispose();
        return img;
    }

    static boolean full(Map<Pos, String> world, int x, int y, int z) { String b = world.get(new Pos(x, y, z)); return b != null && isFull(b); }

    static double[] pr(double x, double y, double z, double ox, double oy) { double k = S * 1.2247; return new double[]{ox + (x * R[0] + z * R[2]) * k, oy - (x * U[0] + y * U[1] + z * U[2]) * k}; }

    static void draw(Graphics2D g, Box b, Map<Pos, String> world, int[][] cover, double ox, double oy) {
        if (b.kind == GLOW || b.kind == FLY) return;
        if (b.kind == SPRITE) { sprite(g, b, world, cover, ox, oy); return; }
        Pos p = b.p;
        double shadeTop = shaded(cover, p.x(), p.y() + 1, p.z()) ? .74 : 1;
        double shadeE = shaded(cover, p.x() + 1, p.y(), p.z()) ? .74 : 1;
        double shadeS = shaded(cover, p.x(), p.y(), p.z() + 1) ? .74 : 1;
        if (b.kind == GHOST) {
            g.setColor(new Color(225, 232, 236, 22));
            for (double[][] f : faces(b)) { Path2D path = poly(f, ox, oy); g.fill(path); g.setColor(new Color(223, 230, 234, 150)); g.setStroke(new BasicStroke(1f)); g.draw(path); g.setColor(new Color(225, 232, 236, 22)); }
            return;
        }
        if (b.kind == FRAME) {
            g.setColor(new Color(0x9c6b3c));
            g.fill(poly(faces(b)[2], ox, oy));
            g.setColor(new Color(0x5d3d22));
            g.draw(poly(faces(b)[2], ox, oy));
            return;
        }
        boolean flat = usesFlat(b.block);
        String i = id(b.block);
        float alpha = i.contains("glass") ? .78f : i.endsWith("water") ? .82f : 1;
        double[][][] fs = faces(b);
        // faces: 0 = east, 1 = south, 2 = top
        boolean cullTop = b.y2 >= p.y() + 1 && full(world, p.x(), p.y() + 1, p.z()) && isFull(b.block);
        boolean cullE = b.x2 >= p.x() + 1 && full(world, p.x() + 1, p.y(), p.z()) && isFull(b.block);
        boolean cullS = b.z2 >= p.z() + 1 && full(world, p.x(), p.y(), p.z() + 1) && isFull(b.block);
        double[] bright = YAW >= 45 ? new double[]{0.80 * shadeE, 0.64 * shadeS, 1.0 * shadeTop} : new double[]{0.62 * shadeE, 0.82 * shadeS, 1.0 * shadeTop};
        boolean[] cull = {cullE, cullS, cullTop};
        for (int f = 0; f < 3; f++) {
            if (cull[f]) continue;
            if (i.endsWith("water") && f != 2) continue;
            Path2D path = poly(fs[f], ox, oy);
            if (flat) {
                Color c = flat(b.block);
                g.setColor(scale(c, bright[f]));
                g.fill(path);
                continue;
            }
            BufferedImage t = faceTex(b.block, f == 2);
            if (t == null) { g.setColor(scale(flat(b.block), bright[f])); g.fill(path); continue; }
            // crop the texture to the part of the block this face covers
            double u0, u1, v0, v1;
            if (f == 2) { u0 = b.x1 - p.x(); u1 = b.x2 - p.x(); v0 = b.z1 - p.z(); v1 = b.z2 - p.z(); }
            else if (f == 0) { u0 = b.z1 - p.z(); u1 = b.z2 - p.z(); v0 = 1 - (b.y2 - p.y()); v1 = 1 - (b.y1 - p.y()); }
            else { u0 = b.x1 - p.x(); u1 = b.x2 - p.x(); v0 = 1 - (b.y2 - p.y()); v1 = 1 - (b.y1 - p.y()); }
            int cx0 = clamp((int) Math.floor(u0 * 16)), cx1 = Math.max(cx0 + 1, clamp((int) Math.ceil(u1 * 16))), cy0 = clamp((int) Math.floor(v0 * 16)), cy1 = Math.max(cy0 + 1, clamp((int) Math.ceil(v1 * 16)));
            BufferedImage crop = t.getSubimage(cx0, cy0, Math.min(16, cx1) - cx0, Math.min(16, cy1) - cy0);
            double[] A, B, C;
            if (f == 2) { A = pr(b.x1, b.y2, b.z1, ox, oy); B = pr(b.x2, b.y2, b.z1, ox, oy); C = pr(b.x1, b.y2, b.z2, ox, oy); }
            else if (f == 0) { A = pr(b.x2, b.y2, b.z1, ox, oy); B = pr(b.x2, b.y2, b.z2, ox, oy); C = pr(b.x2, b.y1, b.z1, ox, oy); }
            else { A = pr(b.x1, b.y2, b.z2, ox, oy); B = pr(b.x2, b.y2, b.z2, ox, oy); C = pr(b.x1, b.y1, b.z2, ox, oy); }
            int cw = crop.getWidth(), ch = crop.getHeight();
            AffineTransform at = new AffineTransform((B[0] - A[0]) / cw, (B[1] - A[1]) / cw, (C[0] - A[0]) / ch, (C[1] - A[1]) / ch, A[0], A[1]);
            Composite oc = g.getComposite();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            g.drawImage(crop, at, null);
            g.setComposite(oc);
            if (bright[f] < 0.999) { g.setColor(new Color(0, 0, 0, (int) Math.round((1 - bright[f]) * 255 * alpha))); g.fill(path); }
        }
    }


    static int clamp(int v) { return Math.max(0, Math.min(15, v)); }

    static boolean shaded(int[][] cover, int x, int y, int z) { return W.in(x, z) && cover[x - X0][z - Z0] > y; }

    static void sprite(Graphics2D g, Box b, Map<Pos, String> world, int[][] cover, double ox, double oy) {
        BufferedImage t = faceTex(b.block, false);
        if (t == null) return;
        Pos p = b.p;
        double[] base = pr(p.x() + .5, p.y(), p.z() + .5, ox, oy);
        double size = S * 1.35;
        double sh = shaded(cover, p.x(), p.y() + 1, p.z()) ? .74 : .97;
        BufferedImage img = sh < .99 ? darken(t, sh) : t;
        g.drawImage(img, (int) Math.round(base[0] - size / 2), (int) Math.round(base[1] - size + S * .25), (int) Math.round(size), (int) Math.round(size), null);
    }

    static final Map<String, BufferedImage> DARK = new HashMap<>();
    static BufferedImage darken(BufferedImage t, double f) {
        return cachedDark(System.identityHashCode(t) + ":" + f, k -> {
            BufferedImage o = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
                int c = t.getRGB(x, y);
                o.setRGB(x, y, c & 0xff000000 | (int) ((c >> 16 & 255) * f) << 16 | (int) ((c >> 8 & 255) * f) << 8 | (int) ((c & 255) * f));
            }
            return o;
        });
    }

    static void glow(Graphics2D g, Box b, double ox, double oy) {
        boolean fly = b.kind == FLY;
        double[] c = fly ? pr(b.x1, b.y1, b.z1, ox, oy) : pr(b.x1 + .5, b.y1 + .5, b.z1 + .5, ox, oy);
        String i = id(b.block);
        Color col = fly ? new Color(214, 240, 120) : i.endsWith("cave_vines_lit") || i.endsWith("candle") ? new Color(255, 196, 92) : SOUL;
        float r = (float) (fly ? S * .35 : i.endsWith("candle") || i.endsWith("vines_lit") ? S * 1.3 : S * 2.6);
        int a = fly ? 150 : 90;
        g.setPaint(new RadialGradientPaint((float) c[0], (float) c[1], r, new float[]{0, 1},
                new Color[]{new Color(col.getRed(), col.getGreen(), col.getBlue(), a), new Color(col.getRed(), col.getGreen(), col.getBlue(), 0)}));
        g.fill(new java.awt.geom.Ellipse2D.Double(c[0] - r, c[1] - r, 2 * r, 2 * r));
        if (!fly) {
            double[] q = pr(b.x1 + .5, b.y1 + .4, b.z1 + .5, ox, oy);
            g.setColor(new Color(220, 255, 255, i.endsWith("soul_lantern") ? 230 : 0));
            g.fill(new java.awt.geom.Ellipse2D.Double(q[0] - 2.2, q[1] - 2.2, 4.4, 4.4));
        }
    }

    static double[][][] faces(Box b) {
        return new double[][][]{
                {{b.x2, b.y1, b.z1}, {b.x2, b.y2, b.z1}, {b.x2, b.y2, b.z2}, {b.x2, b.y1, b.z2}},
                {{b.x1, b.y1, b.z2}, {b.x2, b.y1, b.z2}, {b.x2, b.y2, b.z2}, {b.x1, b.y2, b.z2}},
                {{b.x1, b.y2, b.z1}, {b.x2, b.y2, b.z1}, {b.x2, b.y2, b.z2}, {b.x1, b.y2, b.z2}}};
    }

    static Path2D poly(double[][] pts, double ox, double oy) {
        Path2D path = new Path2D.Double();
        for (int i = 0; i < pts.length; i++) {
            double[] q = pr(pts[i][0], pts[i][1], pts[i][2], ox, oy);
            if (i == 0) path.moveTo(q[0], q[1]); else path.lineTo(q[0], q[1]);
        }
        path.closePath();
        return path;
    }

    static Color scale(Color c, double f) { return new Color((int) (c.getRed() * f), (int) (c.getGreen() * f), (int) (c.getBlue() * f)); }

    // ================= main =================

    static String OVERVIEW = "";

    record V(String key, String title, String sub, java.util.function.Supplier<W> build) {}

    public static void main(String[] args) throws Exception {
        File out = new File(args[0]);
        out.mkdirs();
        if (args.length > 1 && args[1].equals("gothic")) { runGothic(out); return; }
        if (args.length > 1 && args[1].equals("dunkel")) {
            V v = new V("westturm-dunkel", "Gotische Kapelle mit Westturm, dunkel",
                    "Form von Variante 1 (Westturm, Strebebögen, Polygonchor), Material und Licht von Variante 4:\nDeepslate und Blackstone, Fenster in Soul-Blau, Soul Lanterns auf allen Fialen.", EnchantedChapels::gothicDark);
            W w = v.build().get();
            camera(45, 35.264);
            ImageIO.write(render(w, v.title() + " – Gesamtansicht", v.sub(), new int[]{X0, X1, Z0, Z1}, 16), "png", new File(out, "1-gesamt.png"));
            camera(24, 27);
            ImageIO.write(render(w, v.title() + " – von Südosten", v.sub(), new int[]{-19, 19, -12, 46}, 25), "png", new File(out, "2-nah-suedost.png"));
            camera(24, 27);
            ImageIO.write(render(turned(w), v.title() + " – von Nordwesten: Chor und Strebebögen", v.sub(), new int[]{-19, 19, -46, 12}, 25), "png", new File(out, "3-nah-chor.png"));
            System.out.println("missing textures: " + MISSING);
            return;
        }
        boolean towers = args.length > 1;
        List<V> vs = towers ? List.of(
                new V("1-gotischer-spitzturm", "1 · Gotische Kapelle mit Spitzturm",
                        "Strebepfeiler, buntes Stained Glass, Dach aus Deepslate Tiles. Turm 7×7 mit Glockenstube,\nFialen mit Soul Lanterns und einer Nadelspitze, rund 35 Blöcke hoch.", EnchantedChapels::gothicSpire),
                new V("2-rundturm", "2 · Romanische Kapelle mit Rundturm",
                        "Bruchstein aus Cobblestone, Andesite und Tuff, Dach aus Spruce, halbrunde Apsis hinter dem Altar.\nRunder Turm mit Kegeldach, 38 Blöcke hoch.", EnchantedChapels::roundTower),
                new V("3-holzkirche-stufenturm", "3 · Holzkirche mit Stufenturm",
                        "Dunkles Holz auf Steinsockel, Laubengang mit Soul Lanterns. Der Turm wird in drei Stufen schmaler,\nunter jeder Stufe hängen Laternen, oben eine Spitze, rund 38 Blöcke hoch.", EnchantedChapels::woodTower),
                new V("4-zwiebelturm", "4 · Kapelle mit Zwiebelturm",
                        "Weißer Putz aus Calcite, an manchen Stellen abgeplatzt, Rahmen aus Tuff. Dach und Zwiebelhaube\naus Oxidized Copper, Galerie mit Soul Lanterns, rund 36 Blöcke hoch.", EnchantedChapels::onion),
                new V("5-campanile", "5 · Backsteinkirche mit Campanile",
                        "Bricks, Mud Bricks und Terracotta, Ziegeldach, Portal aus Polished Granite. Daneben ein freistehender\nGlockenturm mit Gesimsbändern und offener Glockenstube, rund 36 Blöcke hoch.", EnchantedChapels::campanile)) : List.of(
                new V("1-gotische-ruine", "1 · Gotische Fassadenruine",
                        "Hohe Fassade mit zerbrochener Rosette und Türmchen, dahinter ein Kirchenschiff ohne Dach (nur noch Balken).\nSoul Lanterns an den Balken, auf den Fialen und im Portal.", EnchantedChapels::gothic),
                new V("2-schrein-am-teich", "2 · Schrein am Teich",
                        "Offener Rundtempel aus Sandstone und Quartz Pillars, davor ein Teich mit Trittsteinen und Lily Pads,\nzwei verwitterte Statuen. Item Frames an einer Stele hinter dem Altar.", EnchantedChapels::shrine),
                new V("3-tempel-auf-der-treppe", "3 · Uralter Tempel auf der Treppe",
                        "Terrasse mit breiter Treppe, unten bemooster Stein, oben Terracotta, Granite und Mud Bricks.\nGroßer Rundbogen mit Glow Berries, Säulenstümpfe mit Soul Lanterns.", EnchantedChapels::ancient),
                new V("4-alte-kirche", "4 · Alte Kirche, zugewachsen",
                        "Noch ganz erhalten: Turm mit Glocke und Kreuz, buntes Stained Glass, Dach aus Deepslate Tiles mit Loch.\nVines und Azalea überall.", EnchantedChapels::church));
        String common = "Weg, Friedhofsmauer und Torbogen sind bei allen gleich." + (towers ? " Alle mit intaktem Dach und hohem Turm." : "");
        OVERVIEW = towers ? "Verwunschene Kapelle · 5 Varianten mit Turm" : "Verwunschene Kapelle · 4 Varianten";
        List<BufferedImage> imgs = new ArrayList<>();
        for (V v : vs) {
            long t = System.currentTimeMillis();
            W w = v.build.get();
            camera(45, 35.264);
            BufferedImage img = render(w, v.title + " – Gesamtansicht", v.sub, new int[]{X0, X1, Z0, Z1}, 16);
            ImageIO.write(img, "png", new File(out, v.key + "-a-gesamt.png"));
            camera(24, 27);
            BufferedImage near = render(w, v.title + " – Kapelle und Friedhof", v.sub, new int[]{-19, 19, -10, 46}, 25);
            ImageIO.write(near, "png", new File(out, v.key + "-b-nah.png"));
            imgs.add(near);
            System.out.println("wrote " + v.key + " (" + w.m.size() + " blocks, " + (System.currentTimeMillis() - t) + " ms)");
        }
        ImageIO.write(overview(imgs, vs, common), "png", new File(out, "0-uebersicht.png"));
        System.out.println("missing textures: " + MISSING);
    }

    static BufferedImage overview(List<BufferedImage> imgs, List<V> vs, String common) {
        int tw = 780, gap = 28, top = 150, cols = 2;
        int th = 0;
        List<Image> sc = new ArrayList<>();
        for (BufferedImage i : imgs) {
            BufferedImage c = i.getSubimage(0, 150, i.getWidth(), i.getHeight() - 150);
            int h = c.getHeight() * tw / c.getWidth();
            th = Math.max(th, h);
            sc.add(c.getScaledInstance(tw, h, Image.SCALE_SMOOTH));
        }
        int rows = (imgs.size() + 1) / 2;
        BufferedImage o = new BufferedImage(cols * tw + 3 * gap, top + rows * (th + 56 + gap), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = o.createGraphics();
        g.setPaint(new GradientPaint(0, 0, new Color(0x1d1b2c), 0, o.getHeight(), new Color(0x2c3a3c)));
        g.fillRect(0, 0, o.getWidth(), o.getHeight());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(TEXT);
        g.setFont(TITLE);
        g.drawString(OVERVIEW, 56, 78);
        g.setColor(MUTED);
        g.setFont(BODY);
        g.drawString(common, 56, 114);
        for (int i = 0; i < sc.size(); i++) {
            int x = gap + (i % 2) * (tw + gap), y = top + (i / 2) * (th + 56 + gap);
            g.setColor(TEXT);
            g.setFont(TITLE.deriveFont(25f));
            g.drawString(vs.get(i).title, x, y + 30);
            g.drawImage(sc.get(i), x, y + 46, null);
        }
        g.dispose();
        return o;
    }
}
