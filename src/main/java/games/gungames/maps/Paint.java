package games.gungames.maps;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A block choice that may vary by position, always the same way for the same position. */
@FunctionalInterface
interface Paint {
    BlockState at(int x, int y, int z);

    static Paint of(Block b) {
        BlockState s = b.defaultBlockState();
        return (x, y, z) -> s;
    }

    default Paint speck(Block b, double chance) {
        BlockState s = b.defaultBlockState();
        int salt = BuiltInRegistries.BLOCK.getKey(b).hashCode();
        return (x, y, z) -> Noise.at(x, y, z, salt) < chance ? s : at(x, y, z);
    }
}
