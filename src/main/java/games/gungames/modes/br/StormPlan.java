package games.gungames.modes.br;

import games.gungames.core.Tuning;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** Where the storm goes this match. Every circle lies inside the one before it, so nobody is cut off. */
public record StormPlan(List<Stage> stages) {
    public record Circle(double x, double z, double radius) {
        /** Blocks a point lies outside the edge; negative when inside. */
        public double outside(double px, double pz) { return Math.hypot(px - x, pz - z) - radius; }
    }

    /** Holds {@code from}, then shrinks to {@code to}. Times in ticks. */
    public record Stage(Circle from, Circle to, int start, int hold, int shrink, float damage) {
        public int closesAt() { return start + hold; }
        public int end() { return start + hold + shrink; }

        Circle circle(long tick) {
            double k = Mth.clamp((tick - closesAt()) / (double) shrink, 0, 1);
            return new Circle(Mth.lerp(k, from.x, to.x), Mth.lerp(k, from.z, to.z), Mth.lerp(k, from.radius, to.radius));
        }
    }

    public static StormPlan roll(AABB island, List<Tuning.StormStage> shape, RandomSource rng) {
        List<Stage> out = new ArrayList<>();
        Circle from = new Circle(island.getCenter().x, island.getCenter().z, Math.hypot(island.getXsize(), island.getZsize()) / 2 + 2);
        int start = 0;
        for (Tuning.StormStage s : shape) {
            Circle to = inside(from, s.radius(), island, rng);
            Stage stage = new Stage(from, to, start, s.waitSeconds() * 20, Math.max(1, s.shrinkSeconds() * 20), s.damagePerSecond());
            out.add(stage);
            from = to;
            start = stage.end() + 1;
        }
        return new StormPlan(List.copyOf(out));
    }

    private static Circle inside(Circle outer, double radius, AABB island, RandomSource rng) {
        double reach = Math.max(0, outer.radius - radius);
        double slackX = Math.max(0, island.getXsize() / 2 - radius), slackZ = Math.max(0, island.getZsize() / 2 - radius);
        while (true) {
            double angle = rng.nextDouble() * Math.TAU, distance = Math.sqrt(rng.nextDouble()) * reach;
            double x = outer.x + Math.cos(angle) * distance, z = outer.z + Math.sin(angle) * distance;
            if (Math.abs(x - island.getCenter().x) <= slackX && Math.abs(z - island.getCenter().z) <= slackZ) return new Circle(x, z, radius);
        }
    }

    public Stage at(long tick) {
        return stages.stream().filter(s -> tick <= s.end()).findFirst().orElse(stages.getLast());
    }

    public Circle circle(long tick) { return at(tick).circle(tick); }
    public boolean isFinal(long tick) { return tick >= finalStart(); }
    public int finalStart() { return stages.getLast().start; }
}
