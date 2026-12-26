package games.gungames.maps;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BiConsumer;

/** A map held in memory until {@link #flush} writes the differences to the world. */
final class Canvas {
    private static final int WRITE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private record Sign(BlockPos pos, DyeColor color, List<String> lines) { }

    final List<BattleRoyaleMap.LootSpot> loot = new ArrayList<>();
    private final Long2ObjectOpenHashMap<BlockState[]> sections = new Long2ObjectOpenHashMap<>();
    private final List<Sign> signs = new ArrayList<>();
    private long lastKey = Long.MIN_VALUE;
    @Nullable private BlockState[] last;

    private static int index(int x, int y, int z) { return (y & 15) << 8 | (z & 15) << 4 | x & 15; }

    @Nullable private BlockState[] section(int x, int y, int z, boolean create) {
        long key = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
        if (key == lastKey && (last != null || !create)) return last;
        lastKey = key;
        return last = create ? sections.computeIfAbsent(key, k -> new BlockState[4096]) : sections.get(key);
    }

    BlockState get(int x, int y, int z) {
        BlockState[] s = section(x, y, z, false);
        BlockState b = s == null ? null : s[index(x, y, z)];
        return b == null ? AIR : b;
    }

    void set(int x, int y, int z, BlockState b) { section(x, y, z, true)[index(x, y, z)] = b; }

    void sign(BlockPos pos, DyeColor color, List<String> lines) { signs.add(new Sign(pos, color, lines)); }

    private void each(BiConsumer<BlockPos, BlockState> use) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (var e : sections.long2ObjectEntrySet()) {
            SectionPos at = SectionPos.of(e.getLongKey());
            for (int i = 0; i < 4096; i++) {
                BlockState s = e.getValue()[i];
                if (s != null) use.accept(p.set(at.minBlockX() + (i & 15), at.minBlockY() + (i >> 8), at.minBlockZ() + (i >> 4 & 15)), s);
            }
        }
    }

    void flush(ServerLevel level) {
        erase(level);
        List<BlockPos> joined = new ArrayList<>();
        each((p, s) -> {
            if (s.getBlock() instanceof CrossCollisionBlock || s.getBlock() instanceof WallBlock || s.getBlock() instanceof StairBlock) joined.add(p.immutable());
            else if (level.getBlockState(p) != s) level.setBlock(p, s, WRITE);
        });
        joined.forEach(p -> level.setBlock(p, get(p.getX(), p.getY(), p.getZ()), WRITE));
        joined.sort(Comparator.comparingInt(p -> -p.getY()));
        joined.forEach(p -> level.setBlock(p, Block.updateFromNeighbourShapes(level.getBlockState(p), level, p), WRITE));
        for (Sign s : signs) {
            if (!(level.getBlockEntity(s.pos) instanceof SignBlockEntity e)) throw new IllegalStateException("no sign at " + s.pos);
            SignText text = new SignText().setColor(s.color).setHasGlowingText(true);
            for (int i = 0; i < s.lines.size(); i++) text = text.setMessage(i, Component.literal(s.lines.get(i)));
            e.setText(text, true);
            e.setWaxed(true);
        }
        settle(level);
    }

    /** Waits for the light engine, so nobody plays in or saves a map that is still half dark. */
    private void settle(ServerLevel level) {
        ServerChunkCache source = level.getChunkSource();
        CompletableFuture<?> lit = CompletableFuture.allOf(chunks().stream()
                .map(c -> source.getLightEngine().waitForPendingTasks(ChunkPos.getX(c), ChunkPos.getZ(c))).toArray(CompletableFuture[]::new));
        while (!lit.isDone()) if (!source.pollTask()) LockSupport.parkNanos(100_000);
    }

    private Set<Long> chunks() {
        Set<Long> chunks = new HashSet<>();
        sections.keySet().forEach((long k) -> chunks.add(ChunkPos.asLong(SectionPos.x(k), SectionPos.z(k))));
        return chunks;
    }

    /** Clears whatever an older version left in the chunks this map covers. */
    private void erase(ServerLevel level) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (long c : chunks()) {
            var chunk = level.getChunk(ChunkPos.getX(c), ChunkPos.getZ(c));
            for (int n = 0; n < chunk.getSectionsCount(); n++) {
                if (chunk.getSection(n).hasOnlyAir()) continue;
                int x = chunk.getPos().getMinBlockX(), y = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(n)), z = chunk.getPos().getMinBlockZ();
                for (int i = 0; i < 4096; i++) {
                    p.set(x + (i & 15), y + (i >> 8), z + (i >> 4 & 15));
                    if (get(p.getX(), p.getY(), p.getZ()).isAir() && !level.getBlockState(p).isAir()) level.setBlock(p, AIR, WRITE);
                }
            }
        }
    }
}
