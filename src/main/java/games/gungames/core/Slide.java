package games.gungames.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The client moves itself; the server decides how often and shows everyone the low pose. */
public final class Slide {
    /** Lets a slide through that arrives a little early because of lag. */
    private static final int SLACK = 5;

    private final Hub hub;
    private final Map<UUID, Long> startedAt = new HashMap<>();
    private long tick;

    Slide(Hub hub) { this.hub = hub; }

    void allow(ServerPlayer p) {
        Tuning t = hub.tuning();
        PacketDistributor.sendToPlayer(p, new Net.SlideRules(t.slideSpeed, t.slideTicks, t.slideCooldownTicks));
    }

    void set(ServerPlayer p, boolean on) {
        if (on) start(p);
        else if (startedAt.containsKey(p.getUUID())) p.setForcedPose(null);
    }

    private void start(ServerPlayer p) {
        Tuning t = hub.tuning();
        Long last = startedAt.get(p.getUUID());
        boolean ready = last == null || tick - last >= t.slideTicks + t.slideCooldownTicks - SLACK;
        if (!ready || p.isSpectator() || p.getAbilities().flying || Freeze.isFrozen(p)) return;
        startedAt.put(p.getUUID(), tick);
        p.setForcedPose(Pose.CROUCHING);
        p.level().playSound(p, p.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1, 0.7f);
    }

    void tick() {
        tick++;
        for (ServerPlayer p : hub.server.getPlayerList().getPlayers()) {
            if (p.getForcedPose() == null) continue;
            if (tick - startedAt.getOrDefault(p.getUUID(), 0L) >= hub.tuning().slideTicks) p.setForcedPose(null);
            else if (p.onGround()) dust(p);
        }
    }

    private static void dust(ServerPlayer p) {
        BlockPos below = p.getBlockPosBelowThatAffectsMyMovement();
        BlockState ground = p.level().getBlockState(below);
        if (!ground.isAir()) p.serverLevel().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), p.getX(), p.getY() + 0.1, p.getZ(), 3, 0.2, 0, 0.2, 0.02);
    }

    void forget(ServerPlayer p) { startedAt.remove(p.getUUID()); }
}
