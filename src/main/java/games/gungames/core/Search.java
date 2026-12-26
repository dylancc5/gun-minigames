package games.gungames.core;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** How long players go without an enemy on their screen, and without a fight. {@code tools/balance.py} turns this into one number per map. */
final class Search {
    private static final int EVERY = 10, SHORTEST = 40;
    /** Half the width of a normal field of view. */
    private static final double IN_VIEW = Math.cos(Math.toRadians(50));

    /** Waits in seconds, per player. */
    private static final class Waits {
        private final Map<UUID, Long> since = new HashMap<>();
        private final Map<String, List<Long>> ended = new TreeMap<>();

        void end(ServerPlayer p, long tick) {
            Long start = since.put(p.getUUID(), tick);
            if (start != null && tick - start >= SHORTEST) ended.computeIfAbsent(p.getScoreboardName(), n -> new ArrayList<>()).add((tick - start) / 20);
        }
    }

    private final Waits unseen = new Waits(), quiet = new Waits();

    void spawned(ServerPlayer p, long tick) {
        unseen.since.put(p.getUUID(), tick);
        quiet.since.put(p.getUUID(), tick);
    }

    void fought(ServerPlayer p, long tick) { quiet.end(p, tick); }

    void died(ServerPlayer p, long tick) {
        for (Waits w : List.of(unseen, quiet)) {
            w.end(p, tick);
            w.since.remove(p.getUUID());
        }
    }

    void tick(Match m, long tick) {
        if (tick % EVERY != 0) return;
        List<ServerPlayer> fighting = m.players().stream().filter(m::isFighting).toList();
        for (ServerPlayer p : fighting) {
            if (fighting.stream().anyMatch(o -> o != p && !m.areMates(p, o) && sees(p, o))) unseen.end(p, tick);
        }
    }

    Map<String, ?> result() { return Map.of("unseen", unseen.ended, "quiet", quiet.ended); }

    private static boolean sees(ServerPlayer p, ServerPlayer o) {
        Vec3 eye = p.getEyePosition();
        for (Vec3 at : new Vec3[]{o.getEyePosition(), o.getBoundingBox().getCenter()}) {
            if (at.subtract(eye).normalize().dot(p.getLookAngle()) < IN_VIEW) continue;
            if (p.level().clip(new ClipContext(eye, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }
}
