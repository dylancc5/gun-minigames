package games.gungames.maps;

import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Trees and rocks standing on y=0 at the brush origin. A canopy starts above head height for ground that climbs up to {@code rise} blocks under it. */
final class Nature {
    static final Paint ROCK = Paint.of(Blocks.STONE).speck(Blocks.ANDESITE, 0.35).speck(Blocks.MOSSY_COBBLESTONE, 0.15).speck(Blocks.TUFF, 0.1);

    static void broadleaf(Brush b, Block log, Block leaves, int rise, int seed) {
        int trunk = 5 + rise + Noise.pick(0, 0, 0, seed, 3);
        double size = 2.3 + Noise.at(1, 0, 0, seed) * 1.1;
        b.fill(0, 0, 0, 0, trunk, 0, log);
        canopy(b, trunk, size, leaves, seed);
    }

    private static void canopy(Brush b, int trunk, double size, Block leaves, int seed) {
        BlockState leaf = States.leaves(leaves);
        double[] radius = {size - 0.5, size, size, size - 0.9, 1.1};
        for (int layer = 0; layer < radius.length; layer++) {
            double r = radius[layer] + 0.3;
            int reach = (int) Math.ceil(r), y = trunk - 2 + layer;
            for (int x = -reach; x <= reach; x++)
                for (int z = -reach; z <= reach; z++) {
                    double d = Math.hypot(x, z);
                    if (d < r && (d < r - 0.8 || layer > 1 || Noise.at(x, y, z, seed) < 0.75)) b.put(x, y, z, leaf);
                }
        }
    }

    static void spruce(Brush b, int rise, int seed) {
        int height = 9 + rise + Noise.pick(0, 0, 0, seed, 5);
        BlockState leaf = States.leaves(Blocks.SPRUCE_LEAVES);
        b.fill(0, 0, 0, 0, height - 2, 0, Blocks.SPRUCE_LOG);
        for (int y = 3 + rise; y <= height + 1; y++) {
            double r = y >= height ? 0 : Math.clamp((height + 2 - y) * 0.34 * ((height - y) % 2 == 0 ? 1.15 : 0.7), 1, 2.8);
            int reach = (int) Math.ceil(r);
            for (int x = -reach; x <= reach; x++)
                for (int z = -reach; z <= reach; z++) if (Math.hypot(x, z) <= r) b.put(x, y, z, leaf);
        }
    }

    static void bush(Brush b, Block leaves, int seed) {
        BlockState leaf = States.leaves(leaves);
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++)
                for (int y = 0; y <= 1; y++) if (Math.abs(x) + Math.abs(z) + y < 2 || Noise.at(x, y, z, seed) < 0.45) b.put(x, y, z, leaf);
    }

    /** Head-high boulder, half sunk in the ground. */
    static void boulder(Brush b, int seed) { boulder(b, seed, ROCK); }

    static void boulder(Brush b, int seed, Paint rock) {
        double rx = 1.5 + Noise.at(0, 0, 0, seed) * 1.4, rz = 1.4 + Noise.at(0, 1, 0, seed) * 1.2, ry = 1.9 + Noise.at(0, 2, 0, seed) * 0.8;
        for (int x = -3; x <= 3; x++)
            for (int z = -3; z <= 3; z++)
                for (int y = -2; y <= 2; y++) if (x * x / (rx * rx) + z * z / (rz * rz) + y * y / (ry * ry) < 1 + Noise.at(x, y, z, seed) * 0.25) b.set(x, y, z, rock);
    }

    static void fallenLog(Brush b, Block log, int length) {
        b.fill(0, 0, 0, length - 1, 0, 0, States.axis(log, Axis.X));
        b.set(1, 1, 0, Blocks.MOSS_CARPET);
        b.set(length - 2, 1, 0, Blocks.MOSS_CARPET);
        b.set(-1, 0, 1, log);
        b.set(-1, 1, 1, log);
    }

    static void haystack(Brush b) {
        b.fill(0, 0, 0, 1, 1, 1, States.axis(Blocks.HAY_BLOCK, Axis.X));
        b.fill(2, 0, 0, 2, 0, 1, States.axis(Blocks.HAY_BLOCK, Axis.X));
    }
}
