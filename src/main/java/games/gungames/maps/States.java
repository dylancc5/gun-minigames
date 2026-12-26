package games.gungames.maps;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

final class States {
    static final BlockState LAMP = Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true);
    static final BlockState LANTERN = Blocks.LANTERN.defaultBlockState();
    static final BlockState HANGING_LANTERN = LANTERN.setValue(LanternBlock.HANGING, true);

    /** @param high the side the stair climbs towards */
    static BlockState stair(Block b, Direction high) { return b.defaultBlockState().setValue(StairBlock.FACING, high); }
    static BlockState stairTop(Block b, Direction high) { return stair(b, high).setValue(StairBlock.HALF, Half.TOP); }
    static BlockState slabTop(Block b) { return b.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP); }
    static BlockState axis(Block b, Direction.Axis a) { return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, a); }
    static BlockState facing(Block b, Direction d) { return b.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, d); }
    static BlockState leaves(Block b) { return b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true); }
    static BlockState light(int level) { return Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, level); }

    /** An iron trapdoor standing open against the block on its {@code back} side. */
    static BlockState plate(Direction back) { return flap(back.getOpposite()).setValue(TrapDoorBlock.OPEN, true); }
    static BlockState flap(Direction facing) { return Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, facing); }
    static BlockState flapTop(Direction facing) { return flap(facing).setValue(TrapDoorBlock.HALF, Half.TOP); }
}
