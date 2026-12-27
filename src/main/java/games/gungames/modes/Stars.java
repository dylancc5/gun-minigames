package games.gungames.modes;

import games.gungames.core.Hub;
import games.gungames.maps.Maps;
import games.gungames.stats.MatchLog;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** The star a dead player leaves behind: whoever touches it first gets full health, ammo and gadgets. It never enters an inventory. */
final class Stars {
    private static final double REACH = 0.8;

    private record Star(ItemEntity item, long until) { }

    private final List<Star> stars = new ArrayList<>();
    private final Hub hub;
    private final MatchLog log;
    private final Consumer<ServerPlayer> refill;

    Stars(Hub hub, MatchLog log, Consumer<ServerPlayer> refill) {
        this.hub = hub;
        this.log = log;
        this.refill = refill;
    }

    void drop(ServerPlayer dead, long tick) {
        if (dead.getY() < Maps.VOID_Y) return;
        ServerLevel level = dead.serverLevel();
        ItemEntity item = new ItemEntity(level, dead.getX(), dead.getY() + 0.5, dead.getZ(), new ItemStack(Items.NETHER_STAR), 0, 0.2, 0);
        item.setNeverPickUp();
        item.setUnlimitedLifetime();
        item.setGlowingTag(true);
        level.addFreshEntity(item);
        stars.add(new Star(item, tick + hub.tuning().starSeconds * 20L));
    }

    void tick(long tick, List<ServerPlayer> fighting) {
        for (Star s : List.copyOf(stars)) {
            ServerPlayer taker = fighting.stream().filter(p -> p.getBoundingBox().inflate(REACH, 0.5, REACH).intersects(s.item.getBoundingBox())).findFirst().orElse(null);
            if (taker == null && tick < s.until) continue;
            stars.remove(s);
            s.item.discard();
            if (taker != null) take(taker, tick);
        }
    }

    private void take(ServerPlayer p, long tick) {
        log.event("star", tick, Map.of("player", p.getScoreboardName(), "healed", p.getMaxHealth() - p.getHealth()));
        p.setHealth(p.getMaxHealth());
        refill.accept(p);
        p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 20, 0.3, 0.5, 0.3, 0.08);
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1, 1.6f);
    }

    void clear() {
        stars.forEach(s -> s.item.discard());
        stars.clear();
    }
}
