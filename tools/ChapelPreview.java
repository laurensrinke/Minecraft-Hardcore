import de.laurensrinke.hardcore.ChapelDesign;
import de.laurensrinke.hardcore.ChapelDesign.Pos;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import java.util.function.Predicate;

/**
 * Renders preview PNGs of the Kapelle from ChapelDesign (the definition the plugin builds from).
 * Run: gradlew compileJava, then java -cp build/classes/java/main tools/ChapelPreview.java <out-dir>
 */
public class ChapelPreview {
    static final Color BG_TOP = new Color(0x161a1f), BG_BOTTOM = new Color(0x232a31);
    static final Color TEXT = new Color(0xe9e6e1), MUTED = new Color(0x98a2ab), SOUL = new Color(0x62d8e4);
    static final Font TITLE = new Font("Segoe UI Semibold", Font.PLAIN, 34), BODY = new Font("Segoe UI", Font.PLAIN, 20),
            SMALL = new Font("Segoe UI", Font.PLAIN, 17);

    /** Marks where a future cross stands: drawn as an outline only. */
    static final Color GHOST = new Color(0xdfe6ea);
    static final ChapelDesign design = new ChapelDesign();
    /** Small plants: drawn as a little tuft, not a cube. */
    static final Set<String> PLANTS = Set.of("short_grass", "tall_grass", "fern", "large_fern", "bush", "firefly_bush", "lily_of_the_valley",
            "azure_bluet", "oxeye_daisy", "cornflower", "allium", "brown_mushroom", "red_mushroom");

    public static void main(String[] args) throws Exception {
        File out = new File(args.length > 0 ? args[0] : "tmp/preview");
        out.mkdirs();
        Map<Pos, String> world = withSurroundings(design.blocks());
        save(iso(world, false, false, b -> true, "Kapelle von Südosten",
                        "Westturm mit Portal, Friedhof (24 Grabplätze) in der verfallenen Mauer, zerbrochener Torbogen, Weg, Bewuchs"),
                new File(out, "1-kapelle-suedost.png"));
        save(iso(world, true, false, b -> true, "Kapelle von Nordwesten", "Polygonchor, Strebebögen mit Fialen und Soul Lanterns"),
                new File(out, "2-kapelle-nordwest.png"));
        save(iso(world, false, true, p -> !(p.y() >= 6 && p.z() <= 26 && p.z() >= -5 && Math.abs(p.x()) <= 9),
                        "Innenraum (Dach abgenommen)", "Altar im Chor, 14 Item-Frame-Plätze an der Altarwand, Bänke, Soul Lanterns"),
                new File(out, "3-kapelle-innen.png"));
        save(plan(), new File(out, "4-grundriss.png"));
    }

    /** A grass apron and a few dark oaks around the build area, only for context in the picture. */
    static Map<Pos, String> withSurroundings(Map<Pos, String> blocks) {
        Map<Pos, String> w = new LinkedHashMap<>();
        for (int x = ChapelDesign.MIN.x() - 6; x <= ChapelDesign.MAX.x() + 6; x++)
            for (int z = ChapelDesign.MIN.z() - 6; z <= ChapelDesign.MAX.z() + 4; z++)
                w.put(new Pos(x, 0, z), Math.floorMod(ChapelDesign.hash(x, 0, z), 4) == 0 ? "minecraft:podzol" : "minecraft:grass_block");
        w.putAll(blocks);
        // Only to the sides of both views (extreme x - z), so no tree hides the chapel.
        int[][] trees = {{23, -6}, {24, 4}, {22, -1}, {-23, 40}, {-22, 48}, {-24, 30}};
        for (int[] t : trees) {
            for (int y = 1; y <= 5; y++) w.put(new Pos(t[0], y, t[1]), "minecraft:dark_oak_log");
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++)
                    for (int y = 5; y <= 7; y++)
                        if (Math.abs(dx) + Math.abs(dz) + Math.abs(y - 6) <= 3 && !(dx == 0 && dz == 0 && y == 5))
                            w.putIfAbsent(new Pos(t[0] + dx, y, t[1] + dz), "minecraft:dark_oak_leaves");
        }
        return w;
    }

    // ---- isometric ----

    /** lit = brightness of the faces top, east, west, south, north (indoor faces are in shadow). */
    record Box(double x1, double y1, double z1, double x2, double y2, double z2, Color c, float alpha, double[] lit) {
        Box(double x1, double y1, double z1, double x2, double y2, double z2, Color c, float alpha) {
            this(x1, y1, z1, x2, y2, z2, c, alpha, new double[]{1, 1, 1, 1, 1});
        }
    }

    static BufferedImage iso(Map<Pos, String> world, boolean fromNorthWest, boolean cutaway, Predicate<Pos> keep, String title, String sub) {
        double s = 19; // pixels per block edge
        List<Box> boxes = new ArrayList<>();
        world.forEach((p, b) -> {
            if (!keep.test(p)) return;
            for (Box x : shape(p, b)) {
                Predicate<Pos> dark = q -> !cutaway && !world.containsKey(q) && indoors(q);
                double[] lit = {
                        dark.test(x.y2 >= p.y() + 1 ? new Pos(p.x(), p.y() + 1, p.z()) : p) ? .4 : 1,
                        dark.test(x.x2 >= p.x() + 1 ? new Pos(p.x() + 1, p.y(), p.z()) : p) ? .4 : 1,
                        dark.test(x.x1 <= p.x() ? new Pos(p.x() - 1, p.y(), p.z()) : p) ? .4 : 1,
                        dark.test(x.z2 >= p.z() + 1 ? new Pos(p.x(), p.y(), p.z() + 1) : p) ? .4 : 1,
                        dark.test(x.z1 <= p.z() ? new Pos(p.x(), p.y(), p.z() - 1) : p) ? .4 : 1};
                boxes.add(new Box(x.x1, x.y1, x.z1, x.x2, x.y2, x.z2, x.c, x.alpha, lit));
            }
        });
        // Each light also gets an invisible marker box (alpha 0): its glow is painted in depth order, so walls in front hide it
        world.forEach((p, b) -> { if (keep.test(p) && color(b).equals(SOUL)) boxes.add(cube(p.x(), p.y(), p.z(), SOUL, 0)); });
        for (Pos f : design.frameSlots())
            boxes.add(new Box(f.x() + .1, f.y() + .1, f.z(), f.x() + .9, f.y() + .9, f.z() + .08, new Color(0xb8904f), 1));
        for (Pos p : design.plots()) ghostCross(boxes, p);
        if (fromNorthWest) boxes.replaceAll(ChapelPreview::turn);
        boxes.sort(Comparator.comparingDouble(b -> (b.x1 + b.x2) + (b.y1 + b.y2) + (b.z1 + b.z2)));

        double minX = Double.MAX_VALUE, maxX = -minX, minY = minX, maxY = -minX;
        for (Box b : boxes)
            for (double[] v : new double[][]{{b.x1, b.y2, b.z1}, {b.x2, b.y1, b.z2}, {b.x1, b.y1, b.z2}, {b.x2, b.y2, b.z1}}) {
                double px = (v[0] - v[2]) * s * 0.866, py = (v[0] + v[2]) * s * 0.5 - v[1] * s;
                minX = Math.min(minX, px); maxX = Math.max(maxX, px); minY = Math.min(minY, py); maxY = Math.max(maxY, py);
            }
        int pad = 70, head = 160;
        int w = (int) (maxX - minX) + 2 * pad, h = (int) (maxY - minY) + head + pad;
        BufferedImage img = canvas(Math.max(w, 1200), h, title, sub);
        Graphics2D g = (Graphics2D) img.getGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double ox = (Math.max(w, 1200) - (maxX - minX)) / 2 - minX, oy = head - minY;
        for (Box b : boxes) {
            if (b.alpha > 0) { drawBox(g, b, s, ox, oy); continue; }
            double cxp = ox + ((b.x1 + b.x2) / 2 - (b.z1 + b.z2) / 2) * s * 0.866;
            double cyp = oy + ((b.x1 + b.x2) / 2 + (b.z1 + b.z2) / 2) * s * 0.5 - (b.y1 + b.y2) / 2 * s;
            float r = (float) (s * 2.2);
            g.setPaint(new RadialGradientPaint((float) cxp, (float) cyp, r, new float[]{0, 1},
                    new Color[]{new Color(98, 216, 228, 90), new Color(98, 216, 228, 0)}));
            g.fill(new java.awt.geom.Ellipse2D.Double(cxp - r, cyp - r, 2 * r, 2 * r));
        }
        g.dispose();
        return img;
    }

    /** Air inside the nave, the tower and the doorways (a copy of the design's rooms, only for shading). */
    static boolean indoors(Pos p) {
        int x = Math.abs(p.x()), y = p.y(), z = p.z(), dz = Math.abs(z - 22);
        return x <= 4 && z >= 3 && z <= 17 && y >= 1 && (y <= 10 || x <= 5 - (y - 11) / 2)
                || z < 3 && y >= 1 && y <= 10 && x <= 4 && x + (3 - z) <= 6
                || x <= 2 && dz <= 2 && y >= 1 && (y <= 14 || y >= 16 && y <= 26 && x + dz <= 3);
    }

    /** Seen from the north-west = the world turned 180 degrees about the vertical axis. */
    static Box turn(Box b) {
        double[] l = b.lit;
        return new Box(-b.x2, b.y1, -b.z2, -b.x1, b.y2, -b.z1, b.c, b.alpha, new double[]{l[0], l[2], l[1], l[4], l[3]});
    }

    static void ghostCross(List<Box> boxes, Pos p) {
        Color ob = GHOST;
        for (int y = 0; y < 3; y++) boxes.add(cube(p.x(), p.y() + y, p.z(), ob, 1));
        boxes.add(cube(p.x() - 1, p.y() + 1, p.z(), ob, 1));
        boxes.add(cube(p.x() + 1, p.y() + 1, p.z(), ob, 1));
    }

    static Box cube(double x, double y, double z, Color c, float a) { return new Box(x, y, z, x + 1, y + 1, z + 1, c, a); }

    static void drawBox(Graphics2D g, Box b, double s, double ox, double oy) {
        // screen = ((x - z) * cos30, (x + z) * sin30 - y) * s
        java.util.function.BiFunction<double[], Void, double[]> pr = (v, n) -> new double[]{
                ox + (v[0] - v[2]) * s * 0.866, oy + (v[0] + v[2]) * s * 0.5 - v[1] * s};
        double[][] top = {{b.x1, b.y2, b.z1}, {b.x2, b.y2, b.z1}, {b.x2, b.y2, b.z2}, {b.x1, b.y2, b.z2}};
        double[][] east = {{b.x2, b.y1, b.z1}, {b.x2, b.y2, b.z1}, {b.x2, b.y2, b.z2}, {b.x2, b.y1, b.z2}};
        double[][] south = {{b.x1, b.y1, b.z2}, {b.x2, b.y1, b.z2}, {b.x2, b.y2, b.z2}, {b.x1, b.y2, b.z2}};
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, b.alpha));
        boolean ghost = b.c == GHOST;
        face(g, pr, east, shade(b.c, 0.78 * b.lit[1]), ghost);
        face(g, pr, south, shade(b.c, 0.62 * b.lit[3]), ghost);
        face(g, pr, top, shade(b.c, b.lit[0]), ghost);
        g.setComposite(AlphaComposite.SrcOver);
    }

    static void face(Graphics2D g, java.util.function.BiFunction<double[], Void, double[]> pr, double[][] pts, Color c, boolean ghost) {
        Path2D path = new Path2D.Double();
        for (int i = 0; i < pts.length; i++) {
            double[] q = pr.apply(pts[i], null);
            if (i == 0) path.moveTo(q[0], q[1]); else path.lineTo(q[0], q[1]);
        }
        path.closePath();
        if (ghost) {
            g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 40));
            g.fill(path);
            g.setColor(new Color(0xdfe6ea));
            g.setStroke(new BasicStroke(1.4f));
            g.draw(path);
            return;
        }
        g.setColor(c);
        g.fill(path);
        g.setColor(new Color(0, 0, 0, 38));
        g.setStroke(new BasicStroke(0.8f));
        g.draw(path);
    }

    /** The visible shape of a block, roughly: stairs, slabs, posts, panes and small things are not full cubes. */
    static List<Box> shape(Pos p, String block) {
        Color c = color(block);
        double x = p.x(), y = p.y(), z = p.z();
        String id = block.replaceAll("\\[.*", "");
        Map<String, String> st = states(block);
        if (id.endsWith("_stairs")) {
            boolean topHalf = "top".equals(st.get("half"));
            double sy = topHalf ? y + .5 : y;
            double hy = topHalf ? y : y + .5;
            Box slab = new Box(x, sy, z, x + 1, sy + .5, z + 1, c, 1);
            Box step = switch (st.getOrDefault("facing", "north")) {
                case "north" -> new Box(x, hy, z, x + 1, hy + .5, z + .5, c, 1);
                case "south" -> new Box(x, hy, z + .5, x + 1, hy + .5, z + 1, c, 1);
                case "west" -> new Box(x, hy, z, x + .5, hy + .5, z + 1, c, 1);
                default -> new Box(x + .5, hy, z, x + 1, hy + .5, z + 1, c, 1);
            };
            return List.of(slab, step);
        }
        if (id.endsWith("_slab")) return List.of(new Box(x, y, z, x + 1, y + .5, z + 1, c, 1));
        if (id.endsWith("_wall")) return List.of(new Box(x + .25, y, z + .25, x + .75, y + 1, z + .75, c, 1));
        if (id.endsWith("_pane") || id.equals("minecraft:iron_bars")) {
            float a = id.endsWith("_pane") ? .85f : 1;
            if ("true".equals(st.get("north"))) return List.of(new Box(x + .44, y, z, x + .56, y + 1, z + 1, c, a));
            if ("true".equals(st.get("east"))) return List.of(new Box(x, y, z + .44, x + 1, y + 1, z + .56, c, a));
            return List.of(new Box(x + .4, y, z + .4, x + .6, y + 1, z + .6, c, a));
        }
        if (id.endsWith("lantern")) {
            double o = "true".equals(st.get("hanging")) ? .15 : 0;
            return List.of(new Box(x + .3, y + o, z + .3, x + .7, y + o + .55, z + .7, c, 1));
        }
        if (id.endsWith("wall_torch")) {
            double dx = "east".equals(st.get("facing")) ? 0 : .8;
            return List.of(new Box(x + dx, y + .2, z + .42, x + dx + .2, y + .85, z + .58, c, 1));
        }
        if (id.endsWith("_chain")) return List.of(new Box(x + .44, y, z + .44, x + .56, y + 1, z + .56, c, 1));
        if (id.endsWith("candle")) return List.of(new Box(x + .3, y, z + .3, x + .7, y + .45, z + .7, c, 1));
        if (id.endsWith("_skull")) return List.of(new Box(x + .25, y, z + .25, x + .75, y + .5, z + .75, c, 1));
        if (id.endsWith("bell")) return List.of(new Box(x + .25, y + .1, z + .25, x + .75, y + .8, z + .75, c, 1));
        if (id.endsWith("_stained_glass")) return List.of(new Box(x, y, z, x + 1, y + 1, z + 1, c, .85f));
        if (id.endsWith("cobweb")) return List.of(new Box(x + .05, y + .05, z + .05, x + .95, y + .95, z + .95, c, .38f));
        if (id.endsWith("_leaves")) return List.of(new Box(x, y, z, x + 1, y + 1, z + 1, c, .92f));
        if (id.endsWith("moss_carpet") || id.endsWith("leaf_litter")) return List.of(new Box(x, y, z, x + 1, y + .07, z + 1, c, 1));
        if (id.endsWith(":vine")) {
            String side = st.keySet().stream().filter(k -> "true".equals(st.get(k))).findFirst().orElse("north");
            return List.of(switch (side) {
                case "west" -> new Box(x, y, z, x + .07, y + 1, z + 1, c, .95f);
                case "east" -> new Box(x + .93, y, z, x + 1, y + 1, z + 1, c, .95f);
                case "south" -> new Box(x, y, z + .93, x + 1, y + 1, z + 1, c, .95f);
                default -> new Box(x, y, z, x + 1, y + 1, z + .07, c, .95f);
            });
        }
        if (PLANTS.contains(id.replace("minecraft:", ""))) return List.of(new Box(x + .25, y, z + .25, x + .75, y + .7, z + .75, c, .95f));
        return List.of(new Box(x, y, z, x + 1, y + 1, z + 1, c, 1));
    }

    static Map<String, String> states(String block) {
        Map<String, String> m = new HashMap<>();
        int i = block.indexOf('[');
        if (i < 0) return m;
        for (String kv : block.substring(i + 1, block.length() - 1).split(",")) {
            String[] a = kv.split("=");
            m.put(a[0], a[1]);
        }
        return m;
    }

    /** Approximate top-face colour of each block, from the vanilla textures. */
    static Color color(String block) {
        String id = block.replaceAll("\\[.*", "").replace("minecraft:", "");
        int rgb = switch (id) {
            case "grass_block" -> 0x5d7f3a;
            case "podzol" -> 0x5f4426;
            case "coarse_dirt" -> 0x6b4e35;
            case "dirt_path" -> 0x8a7046;
            case "rooted_dirt" -> 0x7a5a3e;
            case "gravel" -> 0x7f7b78;
            case "mossy_cobblestone" -> 0x5f6e4f;
            case "stone_bricks", "stone_brick_stairs", "stone_brick_slab", "stone_brick_wall" -> 0x7c7c7c;
            case "chiseled_stone_bricks" -> 0x787878;
            case "polished_blackstone", "polished_blackstone_slab" -> 0x35303a;
            case "polished_blackstone_bricks", "polished_blackstone_brick_stairs" -> 0x2f2a33;
            case "cyan_stained_glass" -> 0x2f8a96;
            case "light_blue_stained_glass" -> 0x5ea3d4;
            case "blue_stained_glass" -> 0x3445a8;
            case "cobbled_deepslate" -> 0x4b4b50;
            case "polished_deepslate", "polished_deepslate_stairs", "polished_deepslate_wall" -> 0x48484c;
            case "deepslate_tiles", "deepslate_tile_stairs", "deepslate_tile_slab", "deepslate_tile_wall" -> 0x37373b;
            case "deepslate_bricks", "deepslate_brick_stairs" -> 0x515156;
            case "cracked_deepslate_bricks" -> 0x434347;
            case "chiseled_deepslate" -> 0x3a3a3e;
            case "crying_obsidian" -> 0x3b1f6e;
            case "gray_stained_glass_pane" -> 0x3d4248;
            case "iron_bars", "iron_chain" -> 0x6d6f72;
            case "soul_lantern", "soul_wall_torch" -> SOUL.getRGB() & 0xffffff;
            case "candle" -> 0xe8d7a6;
            case "skeleton_skull" -> 0xc9c6bb;
            case "bell" -> 0xd9a93a;
            case "dark_oak_stairs" -> 0x47301a;
            case "dark_oak_log" -> 0x3c2c1c;
            case "dark_oak_leaves" -> 0x2f4a1c;
            case "andesite" -> 0x8a8a8c;
            case "stone" -> 0x7d7d7d;
            case "cobblestone", "cobblestone_wall" -> 0x6f6f6f;
            case "cracked_stone_bricks" -> 0x747474;
            case "mossy_stone_bricks", "mossy_stone_brick_slab", "mossy_stone_brick_wall" -> 0x69745a;
            case "mossy_cobblestone_stairs", "mossy_cobblestone_wall" -> 0x5f6e4f;
            case "tuff", "tuff_bricks" -> 0x6a6b63;
            case "moss_block", "moss_carpet" -> 0x5a7a2c;
            case "vine" -> 0x3f6b22;
            case "azalea_leaves" -> 0x5d7d2e;
            case "flowering_azalea_leaves" -> 0x7a7d4a;
            case "short_grass", "tall_grass" -> 0x6b9142;
            case "fern", "large_fern" -> 0x547d36;
            case "bush" -> 0x4f7a30;
            case "firefly_bush" -> 0xb8c35a;
            case "leaf_litter" -> 0x8a6a35;
            case "lily_of_the_valley" -> 0xeeeeea;
            case "azure_bluet" -> 0xdfe6f2;
            case "oxeye_daisy" -> 0xf2efd8;
            case "cornflower" -> 0x4a6fd6;
            case "allium" -> 0xb46fd8;
            case "brown_mushroom" -> 0x977257;
            case "red_mushroom" -> 0xc23b30;
            case "cobweb" -> 0xe8e8e8;
            default -> throw new IllegalArgumentException("No preview colour for " + id);
        };
        return new Color(rgb);
    }

    static Color shade(Color c, double f) {
        return new Color((int) (c.getRed() * f), (int) (c.getGreen() * f), (int) (c.getBlue() * f));
    }

    // ---- floor plan ----

    static BufferedImage plan() {
        int cell = 22;
        int minX = ChapelDesign.MIN.x(), minZ = ChapelDesign.MIN.z();
        int cols = ChapelDesign.MAX.x() - minX + 1, rows = ChapelDesign.MAX.z() - minZ + 1;
        int left = 120, top = 190, legendW = 560;
        int w = left + cols * cell + 80 + legendW, h = top + rows * cell + 120;
        BufferedImage img = canvas(w, h, "Grundriss", "Blick von oben auf Bodenhöhe; Norden oben, Eingang im Süden");
        Graphics2D g = (Graphics2D) img.getGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Map<Pos, String> b = design.blocks();
        for (int x = 0; x < cols; x++)
            for (int z = 0; z < rows; z++) {
                String block = null;
                for (int y = 2; y >= 0 && block == null; y--) {
                    String s = b.get(new Pos(x + minX, y, z + minZ));
                    if (s != null && !s.contains("cobweb") && !s.contains("candle") && !s.contains("skull") && !s.contains("carpet")
                            && !s.contains("leaf_litter") && !s.contains("vine") && !PLANTS.contains(s.replaceAll("\\[.*", "").replace("minecraft:", ""))) block = s;
                }
                boolean wall = b.containsKey(new Pos(x + minX, 2, z + minZ)) && b.containsKey(new Pos(x + minX, 3, z + minZ))
                        && !b.get(new Pos(x + minX, 2, z + minZ)).contains("_wall");
                Color c = block == null ? new Color(0x2a3036) : wall ? new Color(0x8a8f96) : color(block);
                g.setColor(c);
                g.fillRect(left + x * cell, top + z * cell, cell - 1, cell - 1);
            }
        g.setStroke(new BasicStroke(2.5f));
        g.setColor(new Color(0xd9b067));
        for (Pos f : design.frameSlots())
            if (f.y() == 3) g.drawRect(left + (f.x() - minX) * cell + 3, top + (f.z() - minZ) * cell + 3, cell - 7, cell - 7);
        g.setColor(SOUL);
        g.setFont(SMALL);
        int n = 1;
        for (Pos p : design.plots()) {
            int px = left + (p.x() - minX) * cell, pz = top + (p.z() - minZ) * cell;
            g.setColor(new Color(0x2a2140));
            g.fillRect(px - cell, pz, cell * 3 - 1, cell - 1);
            g.setColor(SOUL);
            g.drawRect(px - cell, pz, cell * 3 - 1, cell - 1);
            String t = String.valueOf(n++);
            g.drawString(t, px + cell / 2 - g.getFontMetrics().stringWidth(t) / 2, pz + cell - 5);
        }
        // compass and labels
        g.setColor(MUTED);
        g.setFont(BODY);
        g.drawString("N ↑", left - 80, top + 20);
        label(g, "Altar", left + (0 - minX) * cell + cell / 2, top + (3 - minZ) * cell + cell + 26);
        label(g, "Turm", left + (0 - minX) * cell + cell / 2, top + (22 - minZ) * cell + 7);
        label(g, "Portal", left + (0 - minX) * cell + cell / 2, top + (28 - minZ) * cell + 14);
        int lx = left + cols * cell + 70, ly = top + 10;
        String[][] legend = {
                {"Chor", "Halbachteck mit Altarwand, davor der Altar mit Kerzen und Schädel"},
                {"Item Frames", "14 Plätze an der Altarwand, 2 Reihen à 7 (gold markiert: untere Reihe)"},
                {"Schiff", "11 breit, 10 hoch, Spitzbogenfenster in Soul-Blau, Strebebögen mit Fialen"},
                {"Westturm", "unten 7 × 7, oben achteckig mit Glocke, Helm mit Maßwerk, 45 Blöcke hoch"},
                {"Friedhof", "6 Reihen à 4 Grabplätze (nummeriert) in der Mauer; weitere Reihen draußen neben dem Weg"},
                {"Friedhofsmauer", "verfallen, unterschiedlich hoch, Soul Lanterns auf Pfeilern, alte Grabsteine innen"},
                {"Torbogen", "im Süden; linke Hälfte und Schlussstein stehen, die rechte liegt im Gras"},
                {"Weg", "vom Portal durchs Tor bis einige Blöcke vor die Mauer"},
                {"Unzerstörbar", "der ganze Bauraum, vom Grund bis zum Himmel"},
                {"Größe", cols + " × " + rows + " Blöcke inkl. Mauer und Weg"},
        };
        for (String[] l : legend) {
            g.setColor(TEXT);
            g.setFont(BODY);
            g.drawString(l[0], lx, ly += 34);
            g.setColor(MUTED);
            g.setFont(SMALL);
            for (String line : wrap(g, l[1], legendW - 40)) g.drawString(line, lx, ly += 24);
            ly += 8;
        }
        g.dispose();
        return img;
    }

    static void label(Graphics2D g, String text, int cx, int baseline) {
        g.setFont(SMALL.deriveFont(Font.BOLD));
        int w = g.getFontMetrics().stringWidth(text);
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRoundRect(cx - w / 2 - 6, baseline - 17, w + 12, 23, 8, 8);
        g.setColor(TEXT);
        g.drawString(text, cx - w / 2, baseline);
    }

    static List<String> wrap(Graphics2D g, String text, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            if (g.getFontMetrics().stringWidth(cur + " " + word) > width && !cur.isEmpty()) { lines.add(cur.toString()); cur.setLength(0); }
            if (!cur.isEmpty()) cur.append(' ');
            cur.append(word);
        }
        lines.add(cur.toString());
        return lines;
    }

    static BufferedImage canvas(int w, int h, String title, String sub) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = (Graphics2D) img.getGraphics();
        g.setPaint(new GradientPaint(0, 0, BG_TOP, 0, h, BG_BOTTOM));
        g.fillRect(0, 0, w, h);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(TEXT);
        g.setFont(TITLE);
        g.drawString(title, 64, 84);
        g.setColor(MUTED);
        g.setFont(BODY);
        g.drawString(sub, 64, 122);
        g.dispose();
        return img;
    }

    static void save(BufferedImage img, File f) throws Exception {
        ImageIO.write(img, "png", f);
        System.out.println("wrote " + f);
    }
}
