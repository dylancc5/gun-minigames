package games.gungames.maps;

import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.stream.Stream;

/** Open ground with rock standing on it. Heights change by at most half a block per step, so every slope can be run without jumping. */
final class Terrain {
    interface Shape { double at(int x, int z); }

    /** Level ground of radius r at height h, blended into its surroundings over {@code blend} blocks. */
    record Pad(int x, int z, double h, int r) {
        boolean covers(int px, int pz) { return Math.hypot(px - x, pz - z) <= r; }
    }

    private static final int BOTTOM = -5;
    private final int reach;
    private final int[][] halves;
    private final int[][] rock;

    /** @param rock height of solid rock at a column, 0 where there is none */
    Terrain(int reach, Shape ground, int blend, List<Pad> pads, Shape rock) { this(reach, ground, blend, pads, rock, List.of()); }

    Terrain(int reach, Shape ground, int blend, List<Pad> pads, Shape rock, List<Trench> trenches) {
        this.reach = reach;
        halves = new int[2 * reach + 1][2 * reach + 1];
        this.rock = new int[2 * reach + 1][2 * reach + 1];
        for (int x = -reach; x <= reach; x++)
            for (int z = -reach; z <= reach; z++) {
                double h = ground.at(x, z);
                for (Pad p : pads) h = Mth.lerp(1 - Mth.smoothstep(Mth.clamp((Math.hypot(x - p.x, z - p.z) - p.r) / blend, 0, 1)), h, p.h);
                halves[x + reach][z + reach] = (int) Math.round(h * 2);
                this.rock[x + reach][z + reach] = (int) Math.round(rock.at(x, z));
            }
        smooth();
        for (Pad p : pads) if (feet(p.x, p.z) != p.h) throw new IllegalStateException("ground at " + p + " came out at " + feet(p.x, p.z));
        trenches.forEach(this::dig);
    }

    /** A cut {@code deep} blocks down with upright sides, three wide, ramping out at both ends. A ledge halfway up around each bend is a way out. */
    record Trench(double deep, int... corners) { }

    private void dig(Trench t) {
        int[] c = t.corners;
        double total = 0, before = 0;
        for (int i = 2; i < c.length; i += 2) total += Math.hypot(c[i] - c[i - 2], c[i + 1] - c[i - 1]);
        int[][] cut = new int[2 * reach + 1][2 * reach + 1];
        for (int i = 2; i < c.length; i += 2) {
            double length = Math.hypot(c[i] - c[i - 2], c[i + 1] - c[i - 1]);
            for (double along = 0; along <= length; along += 0.25) {
                double x = Mth.lerp(along / length, c[i - 2], c[i]), z = Mth.lerp(along / length, c[i - 1], c[i + 1]), at = before + along;
                int down = (int) Math.round(2 * Math.min(t.deep, Math.min(at, total - at) * 0.5));
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                    int px = (int) Math.round(x) + dx, pz = (int) Math.round(z) + dz;
                    if (Math.hypot(px - x, pz - z) <= 1.6) cut[px + reach][pz + reach] = Math.max(cut[px + reach][pz + reach], down);
                }
            }
            before += length;
        }
        int ledge = (int) Math.round(t.deep);
        for (int i = 2; i < c.length - 2; i += 2)
            for (int x = c[i] - 3; x <= c[i] + 3; x++) for (int z = c[i + 1] - 3; z <= c[i + 1] + 3; z++)
                if (Math.hypot(x - c[i], z - c[i + 1]) <= 2.7) cut[x + reach][z + reach] = Math.max(cut[x + reach][z + reach], ledge);
        for (int i = 0; i <= 2 * reach; i++) for (int j = 0; j <= 2 * reach; j++) halves[i][j] -= cut[i][j];
    }

    private void smooth() {
        for (boolean changed = true; changed; ) {
            changed = false;
            for (int i = 0; i <= 2 * reach; i++)
                for (int j = 0; j <= 2 * reach; j++) {
                    int most = 1 + Math.min(Math.min(half(i - 1, j), half(i + 1, j)), Math.min(half(i, j - 1), half(i, j + 1)));
                    if (halves[i][j] <= most) continue;
                    halves[i][j] = most;
                    changed = true;
                }
        }
    }

    private int half(int i, int j) { return i < 0 || j < 0 || i > 2 * reach || j > 2 * reach ? 1000 : halves[i][j]; }

    /** Feet height of a player standing here, if no rock is in the way. */
    double feet(int x, int z) { return halves[x + reach][z + reach] / 2.0; }
    /** The first block above the ground, where things are placed. */
    int floor(int x, int z) { return Mth.floor(feet(x, z)); }
    boolean isRock(int x, int z) { return rock[x + reach][z + reach] > floor(x, z); }

    /** Flat enough for something {@code r} blocks wide, and free of rock. */
    boolean isLevel(int x, int z, int r) {
        for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) if (isRock(x + i, z + j) || Math.abs(feet(x + i, z + j) - feet(x, z)) > 0.5) return false;
        return true;
    }

    void build(Brush b, Paint top, Paint under, BlockState half, Paint stone, Paint cap) {
        for (int x = -reach; x <= reach; x++)
            for (int z = -reach; z <= reach; z++) {
                int h = floor(x, z);
                b.fill(x, BOTTOM, z, x, h - 2, z, under);
                b.set(x, h - 1, z, top);
                if (isRock(x, z)) {
                    int peak = rock[x + reach][z + reach] - 1;
                    b.fill(x, h - 1, z, x, peak - 1, z, stone);
                    b.set(x, peak, z, cap);
                }
                else if (feet(x, z) > h) b.set(x, h, z, half);
            }
    }

    /** A passage 3 wide and 3 high along z, its floor running evenly between the ground at both ends. Where the ground is too thin for a roof it is an open cut. */
    void tunnel(Brush b, int cx, int z1, int z2, Paint ground, BlockState half) {
        for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
            int halves = (int) Math.round(2 * Mth.lerp((z - z1) / (double) (z2 - z1), feet(cx, z1), feet(cx, z2))), y = Math.floorDiv(halves, 2);
            for (int x = cx - 1; x <= cx + 1; x++) {
                b.clear(x, y, z, x, Math.max(y + 2, feet(x, z) <= y + 3.5 ? y + 4 : y + 2), z);
                b.set(x, y - 1, z, ground);
                if (halves % 2 != 0) b.set(x, y, z, half);
            }
        }
    }

    /** A ridge between two points, for use in a rock {@link Shape}. */
    record Ridge(int x1, int z1, int x2, int z2, double half, double top) {
        double at(int x, int z) {
            double dx = x2 - x1, dz = z2 - z1, t = Mth.clamp(((x - x1) * dx + (z - z1) * dz) / Math.max(1, dx * dx + dz * dz), 0, 1);
            double off = Math.hypot(x - x1 - t * dx, z - z1 - t * dz) + Noise.smooth(x, z, 3, 71) * 1.2 - 0.6;
            return off > half ? 0 : top - off / half * 1.5 + Noise.smooth(x, z, 4, 72) * 1.5;
        }
    }

    /** Every ridge and its half-turn copy. */
    static List<Ridge> twins(Ridge... ridges) {
        return Stream.of(ridges).flatMap(r -> Stream.of(r, new Ridge(-r.x1, -r.z1, -r.x2, -r.z2, r.half, r.top))).toList();
    }

    /** {@link Noise#smooth}, the same after a half turn. */
    static double even(int x, int z, double scale, int salt) { return (Noise.smooth(x, z, scale, salt) + Noise.smooth(-x, -z, scale, salt)) / 2; }

    static double highest(List<Ridge> ridges, int x, int z) { return ridges.stream().mapToDouble(r -> r.at(x, z)).max().orElse(0); }
}
