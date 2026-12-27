package games.gungames.modes;

import com.tacz.guns.api.entity.IGunOperator;
import games.gungames.core.Hub;
import games.gungames.core.Kill;
import games.gungames.core.Menu;
import games.gungames.core.Net;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A pitch-black hall. The scope sees body heat but its battery is short, and every shot lights up the shooter. */
public final class Blackout extends SoloMode {
    private static final ResourceLocation RIFLE = ResourceLocation.parse("tacz:hk416d"), SCOPE = ResourceLocation.parse("tacz:scope_reap_ir");
    private static final int FLASH_LIGHT = 8, FLASH_TICKS = 6, FLARE_LIGHT = 11, SPARE_MAGS = 6;

    private final ServerLevel level = hub.server.overworld();
    private final List<Loadout> loadout = List.of(new Loadout(roller.withReserve(roller.build(RIFLE, SCOPE), SPARE_MAGS), ItemStack.EMPTY, flare()));
    /** Ticks of scope each player has left. */
    private final Map<UUID, Float> battery = new HashMap<>();
    /** Lights we placed, and when they go out. */
    private final Map<BlockPos, Long> lights = new HashMap<>();

    public Blackout(Hub hub, Setup setup) { super(hub, setup); }

    private static ItemStack flare() { return Menu.label(new ItemStack(Items.GLOWSTONE_DUST), "Flare"); }

    private static BlockState lit(int strength) { return Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, strength); }

    @Override protected int goal() { return tuning.blackoutKills; }
    @Override protected int minutes() { return tuning.blackoutMinutes; }
    @Override protected List<Loadout> offered(ServerPlayer p) { return loadout; }
    @Override protected boolean reveals() { return false; }
    @Override protected void drop(ServerPlayer dead) { }

    @Override protected void equip(ServerPlayer p) {
        super.equip(p);
        hold(p, 0);
        battery.put(p.getUUID(), full());
        PacketDistributor.sendToPlayer(p, new Net.Dark(true));
    }

    private float full() { return tuning.scopeSeconds * 20; }

    @Override protected void onKill(Kill k) {
        if (k.killer() != null && isFighting(k.killer())) refill(k.killer());
        super.onKill(k);
    }

    @Override protected void onTick() {
        super.onTick();
        if (isOver()) return;
        players().stream().filter(this::isFighting).forEach(this::drain);
        List.copyOf(lights.entrySet()).forEach(e -> {
            if (tick >= e.getValue()) putOut(e.getKey());
            else if (level.getBlockState(e.getKey()).equals(lit(FLARE_LIGHT)) && tick % 2 == 0) {
                Vec3 at = e.getKey().getCenter();
                level.sendParticles(ParticleTypes.FLAME, at.x, at.y - 0.4, at.z, 2, 0.05, 0.05, 0.05, 0.01);
            }
        });
        for (Snowball s : level.getEntitiesOfClass(Snowball.class, setup.arena().bounds(), s -> s.getItem().is(Items.GLOWSTONE_DUST))) level.sendParticles(ParticleTypes.FLAME, s.getX(), s.getY(), s.getZ(), 1, 0, 0, 0, 0);
    }

    /** The experience bar shows what is left of the battery. */
    private void drain(ServerPlayer p) {
        boolean on = IGunOperator.fromLivingEntity(p).getSynAimingProgress() > 0;
        float left = Math.clamp(battery.get(p.getUUID()) + (on ? -1 : full() / (tuning.scopeRechargeSeconds * 20f)), 0, full());
        battery.put(p.getUUID(), left);
        float share = left / full();
        if (share == p.experienceProgress) return;
        p.experienceProgress = share;
        p.connection.send(new ClientboundSetExperiencePacket(share, 0, 0));
    }

    @Override protected void onShot(ServerPlayer p) { light(BlockPos.containing(p.getEyePosition()), FLASH_LIGHT, FLASH_TICKS); }

    @Override protected boolean onUseItem(ServerPlayer p, ItemStack held) {
        if (!held.is(Items.GLOWSTONE_DUST)) return false;
        Snowball flare = new Snowball(level, p);
        flare.setItem(held.copyWithCount(1));
        flare.shootFromRotation(p, p.getXRot(), p.getYRot(), 0, 1.1f, 1);
        level.addFreshEntity(flare);
        level.playSound(null, p.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.7f, 1.4f);
        held.shrink(1);
        return true;
    }

    @Override protected void onFlare(Vec3 at) { light(BlockPos.containing(at), FLARE_LIGHT, tuning.flareSeconds * 20); }

    private void light(BlockPos near, int strength, int ticks) {
        BlockPos.betweenClosedStream(near.offset(-1, -1, -1), near.offset(1, 1, 1)).map(BlockPos::immutable)
                .filter(p -> level.getBlockState(p).isAir() || level.getBlockState(p).is(Blocks.LIGHT)).min(Comparator.comparingDouble(p -> p.distSqr(near))).ifPresent(p -> {
                    if (level.getBlockState(p).getLightEmission() > strength) return;
                    level.setBlockAndUpdate(p, lit(strength));
                    lights.merge(p, tick + ticks, Math::max);
                });
    }

    private void putOut(BlockPos p) {
        lights.remove(p);
        if (level.getBlockState(p).is(Blocks.LIGHT)) level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
    }

    @Override protected void onLeave(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new Net.Dark(false));
        super.onLeave(p);
    }

    @Override protected void onCleanup() {
        super.onCleanup();
        List.copyOf(lights.keySet()).forEach(this::putOut);
        for (ServerPlayer p : players()) PacketDistributor.sendToPlayer(p, new Net.Dark(false));
    }
}
