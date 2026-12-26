package games.gungames.maps;

import games.gungames.GunGames;
import net.minecraft.world.level.block.BarrierBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Invisible wall around every map. Vanilla barriers count as cover in the heightmap, so a barrier ceiling would stop the rain. */
public final class Boundary {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(GunGames.ID);
    private static final DeferredBlock<BarrierBlock> BLOCK = BLOCKS.register("boundary",
            () -> new BarrierBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.BARRIER).forceSolidOff()));

    public static void register(IEventBus modBus) { BLOCKS.register(modBus); }

    /** Keeps the water it stands in, so a wall through the sea stays invisible. */
    public static BlockState replacing(BlockState old) { return state().setValue(BarrierBlock.WATERLOGGED, old.getFluidState().is(Fluids.WATER)); }
    public static BlockState state() { return BLOCK.get().defaultBlockState(); }
}
