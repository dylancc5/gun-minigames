package games.gungames.modes.br;

import games.gungames.maps.BattleRoyaleMap.LootSpot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.joml.Vector3f;

/** A glowing chest that floats down under a gold beam. The beam stays until someone opens it. */
public final class SupplyDrop {
    private static final double START = 70, SPEED = 0.35;
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1, 0.78f, 0.2f), 3);

    public final LootSpot spot;
    private final ServerLevel level;
    private final Entity chest;
    private double height = START;
    private boolean opened;

    public SupplyDrop(ServerLevel level, LootSpot spot) {
        this.level = level;
        this.spot = spot;
        CompoundTag tag = new CompoundTag(), block = new CompoundTag();
        block.putString("Name", "minecraft:chest");
        tag.putString("id", EntityType.getKey(EntityType.BLOCK_DISPLAY).toString());
        tag.put("block_state", block);
        tag.putInt("teleport_duration", 2);
        tag.putInt("glow_color_override", 0xFFC733);
        tag.putFloat("view_range", 4);
        tag.putBoolean("Glowing", true);
        ListTag tags = new ListTag();
        tags.add(StringTag.valueOf(Crates.TAG));
        tag.put("Tags", tags);
        chest = EntityType.loadEntityRecursive(tag, level, e -> {
            e.moveTo(at().getX(), at().getY() + START, at().getZ());
            return e;
        });
        level.addFreshEntity(chest);
    }

    public BlockPos at() { return spot.pos(); }
    public boolean hasLanded() { return height <= 0; }
    public boolean isOpen() { return opened; }
    public void open() { opened = true; }

    /** Returns true on the tick it touches down. */
    public boolean fall(long tick) {
        if (!opened && tick % 5 == 0) beam();
        if (hasLanded()) return false;
        height -= SPEED;
        chest.setPos(at().getX(), at().getY() + Math.max(0, height), at().getZ());
        level.sendParticles(ParticleTypes.CLOUD, at().getX() + 0.5, at().getY() + height + 1.2, at().getZ() + 0.5, 2, 0.3, 0.1, 0.3, 0);
        if (!hasLanded()) return false;
        chest.discard();
        level.sendParticles(ParticleTypes.EXPLOSION, at().getX() + 0.5, at().getY() + 0.5, at().getZ() + 0.5, 4, 0.8, 0.3, 0.8, 0);
        level.playSound(null, at(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 3, 0.7f);
        return true;
    }

    private void beam() {
        for (ServerPlayer p : level.players()) {
            level.sendParticles(p, GOLD, true, at().getX() + 0.5, at().getY() + 32, at().getZ() + 0.5, 70, 0.1, 17, 0.1, 0);
        }
    }
}
