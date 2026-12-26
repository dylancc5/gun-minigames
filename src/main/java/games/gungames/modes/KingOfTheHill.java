package games.gungames.modes;

import games.gungames.core.Hub;
import games.gungames.core.Radar;
import games.gungames.core.Spot;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A second alone on the hill is a point; with two players on it nobody scores. The hill moves every minute. */
public final class KingOfTheHill extends FreeForAll {
    /** The height keeps players on the floor above from scoring. */
    public static final double RADIUS = 4, HEIGHT = 3.5;
    private static final double SPAWN_DISTANCE = 14;
    private static final int RING = 28, BEAM = 26, SOON = 5;
    private static final Vector3f FREE = new Vector3f(1, 1, 1), HELD = new Vector3f(1, 0.78f, 0.2f), CONTESTED = new Vector3f(1, 0.2f, 0.15f);

    private final List<Loadout> loadouts = rollLoadouts(rollTier());
    private final Map<UUID, Integer> ticksHeld = new HashMap<>();
    private BlockPos hill;
    private List<ServerPlayer> onHill = List.of();

    public KingOfTheHill(Hub hub, Setup setup) {
        super(hub, setup);
        hill = otherHill();
    }

    @Override protected void onStart() {
        logHill();
        super.onStart();
    }

    @Override protected int goal() { return tuning.kingPoints; }
    @Override protected int minutes() { return tuning.kingMinutes; }
    @Override protected int score(ServerPlayer p) { return ticksHeld.getOrDefault(p.getUUID(), 0) / 20; }
    @Override protected List<Loadout> offered(ServerPlayer p) { return loadouts; }
    @Override protected boolean isGoodSpawn(Spot s) { return Math.hypot(s.x() - middle().x, s.z() - middle().z) >= SPAWN_DISTANCE; }

    private Vec3 middle() { return Vec3.atBottomCenterOf(hill); }

    private BlockPos otherHill() {
        List<BlockPos> others = new ArrayList<>(setup.arena().hills());
        others.remove(hill);
        return others.get(rng.nextInt(others.size()));
    }

    private void logHill() { log.event("hill", tick, Map.of("pos", List.of(hill.getX(), hill.getY(), hill.getZ()))); }

    private boolean isOnHill(ServerPlayer p) {
        double up = p.getY() - hill.getY();
        return isFighting(p) && up > -1 && up < HEIGHT && Math.hypot(p.getX() - middle().x, p.getZ() - middle().z) <= RADIUS;
    }

    @Override protected void onTick() {
        super.onTick();
        if (isOver()) return;
        if (tick % (tuning.hillSeconds * 20L) == 0) {
            hill = otherHill();
            logHill();
            title(players(), Component.empty(), Component.literal("The hill moved").withStyle(ChatFormatting.GOLD), 40);
            sound(players(), SoundEvents.BELL_BLOCK, 1);
        }
        onHill = players().stream().filter(this::isOnHill).toList();
        if (tick % 5 == 0) draw();
        if (onHill.size() != 1) return;
        ServerPlayer holder = onHill.getFirst();
        if (ticksHeld.merge(holder.getUUID(), 1, Integer::sum) % 20 != 0) return;
        sound(List.of(holder), SoundEvents.NOTE_BLOCK_HAT.value(), 1.6f);
        if (score(holder) >= goal()) win(List.of(holder), "score");
    }

    private void draw() {
        DustParticleOptions dust = new DustParticleOptions(onHill.isEmpty() ? FREE : onHill.size() == 1 ? HELD : CONTESTED, 1.6f);
        Vec3 at = middle();
        for (ServerPlayer p : players()) {
            for (int i = 0; i < RING; i++) {
                double a = Math.TAU * i / RING;
                p.serverLevel().sendParticles(p, dust, true, at.x + Math.cos(a) * RADIUS, at.y + 0.25, at.z + Math.sin(a) * RADIUS, 1, 0, 0, 0, 0);
            }
            p.serverLevel().sendParticles(p, dust, true, at.x, at.y + BEAM / 2d, at.z, BEAM, 0.05, BEAM / 4d, 0.05, 0);
        }
    }

    @Override protected Radar.Marks marks() {
        Vec3 at = middle();
        return new Radar.Marks(null, new Radar.Ring((float) at.x, (float) at.z, (float) RADIUS), List.of(new Radar.Blip(Radar.Kind.HILL, (float) at.x, (float) at.z)));
    }

    @Override protected List<Component> sidebar(ServerPlayer viewer) {
        List<Component> out = new ArrayList<>(super.sidebar(viewer));
        long left = tuning.hillSeconds - tick / 20 % tuning.hillSeconds;
        Vec3 at = middle();
        Component where = !onHill.contains(viewer) ? Component.literal("Hill  " + arrow(viewer, at.x, at.z) + " " + (int) Math.hypot(at.x - viewer.getX(), at.z - viewer.getZ()) + "m").withStyle(ChatFormatting.YELLOW)
                : onHill.size() == 1 ? Component.literal("Scoring").withStyle(ChatFormatting.GREEN) : Component.literal("Contested").withStyle(ChatFormatting.RED);
        out.add(1, where);
        out.add(2, Component.literal("Moves in  " + left + "s").withStyle(left <= SOON ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        return out;
    }
}
