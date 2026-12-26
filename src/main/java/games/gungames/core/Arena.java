package games.gungames.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.stream.Stream;

/** @param hills centers a king of the hill match moves between, at floor height */
public record Arena(String id, String name, String blurb, Item icon, AABB bounds, List<Spot> spawns, List<BlockPos> hills) {
    public Arena(String id, String name, String blurb, Item icon, AABB bounds, List<Spot> spawns) { this(id, name, blurb, icon, bounds, spawns, List.of()); }

    /** @param local offsets from the middle of the floor */
    public Arena withHills(BlockPos... local) {
        BlockPos floor = BlockPos.containing(bounds.getCenter().x, bounds.minY + 1, bounds.getCenter().z);
        return new Arena(id, name, blurb, icon, bounds, spawns, Stream.of(local).map(floor::offset).toList());
    }
}
