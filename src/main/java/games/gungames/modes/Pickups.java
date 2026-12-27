package games.gungames.modes;

import games.gungames.maps.Maps;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/** What a dead player leaves behind, for whoever touches it first. It never enters an inventory. */
final class Pickups {
    static final long FOREVER = Long.MAX_VALUE;
    private static final double REACH = 0.8;

    private record Pickup(ItemEntity item, long until) { }

    private final List<Pickup> lying = new ArrayList<>();
    private final BiConsumer<ServerPlayer, ItemStack> taken;

    Pickups(BiConsumer<ServerPlayer, ItemStack> taken) { this.taken = taken; }

    void drop(ServerPlayer dead, ItemStack what, long until) {
        if (dead.getY() < Maps.VOID_Y) return;
        ServerLevel level = dead.serverLevel();
        ItemEntity item = new ItemEntity(level, dead.getX(), dead.getY() + 0.5, dead.getZ(), what, 0, 0.2, 0);
        item.setNeverPickUp();
        item.setUnlimitedLifetime();
        item.setGlowingTag(true);
        level.addFreshEntity(item);
        lying.add(new Pickup(item, until));
    }

    void tick(long tick, List<ServerPlayer> fighting) {
        for (Pickup s : List.copyOf(lying)) {
            ServerPlayer taker = fighting.stream().filter(p -> p.getBoundingBox().inflate(REACH, 0.5, REACH).intersects(s.item.getBoundingBox())).findFirst().orElse(null);
            if (taker == null && tick < s.until || !lying.remove(s)) continue;
            s.item.discard();
            if (taker == null) continue;
            taker.serverLevel().sendParticles(ParticleTypes.END_ROD, taker.getX(), taker.getY() + 1, taker.getZ(), 20, 0.3, 0.5, 0.3, 0.08);
            taker.level().playSound(null, taker.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1, 1.6f);
            taken.accept(taker, s.item.getItem());
        }
    }

    void clear() {
        lying.forEach(s -> s.item.discard());
        lying.clear();
    }
}
