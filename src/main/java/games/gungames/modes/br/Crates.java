package games.gungames.modes.br;

import games.gungames.maps.BattleRoyaleMap.LootSpot;
import games.gungames.maps.Maps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/** The island's loot containers and everything loose on it. Keeps the whole island loaded while a match runs so cleanup reaches all of it. */
public final class Crates {
    public static final String TAG = "gungames";
    private static final TicketType<ChunkPos> TICKET = TicketType.create("gungames_island", Comparator.comparingLong(ChunkPos::toLong));

    private final ServerLevel level;
    private final AABB island = Maps.BATTLE_ROYALE.arena().bounds();
    private final ChunkPos middle = new ChunkPos(BlockPos.containing(island.getCenter()));
    private final int reach = (int) Math.ceil(Math.max(island.getXsize(), island.getZsize()) / 32) + 3;

    public Crates(ServerLevel level) {
        this.level = level;
        level.getChunkSource().addRegionTicket(TICKET, middle, reach, middle);
        empty();
    }

    /** Chests can't open under a solid block; barrels can. */
    public void place(LootSpot spot, List<ItemStack> items, RandomSource rng) {
        BlockPos pos = spot.pos();
        boolean covered = level.getBlockState(pos.above()).isRedstoneConductor(level, pos.above());
        BlockState state = covered ? Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP)
                : Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.Plane.HORIZONTAL.getRandomDirection(rng));
        level.setBlock(pos, state, Block.UPDATE_ALL);
        Container box = (Container) level.getBlockEntity(pos);
        List<Integer> slots = new ArrayList<>(IntStream.range(0, box.getContainerSize()).boxed().toList());
        for (ItemStack item : items) box.setItem(slots.remove(rng.nextInt(slots.size())), item);
    }

    private void empty() {
        for (LootSpot spot : Maps.BATTLE_ROYALE.lootSpots()) {
            BlockState there = level.getBlockState(spot.pos());
            if (!there.is(Blocks.CHEST) && !there.is(Blocks.BARREL)) continue;
            Clearable.tryClear(level.getBlockEntity(spot.pos()));
            level.setBlock(spot.pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    public void sweep() {
        level.getEntitiesOfClass(Entity.class, island.inflate(48, 128, 48),
                e -> e instanceof ItemEntity || e instanceof Projectile || e.getTags().contains(TAG)).forEach(Entity::discard);
    }

    public void close() {
        empty();
        sweep();
        level.getChunkSource().removeRegionTicket(TICKET, middle, reach, middle);
    }
}
