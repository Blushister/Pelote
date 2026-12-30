package fr.arcadia.pelote.cable;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Map;

/**
 * One block for the whole network. It joins pipes and machines by itself; only a pipe touching a machine has a tick, so
 * the length of a line costs nothing while it carries. A dyed pipe also has a block entity, which holds its colour.
 */
public final class CableBlock extends Block implements EntityBlock {
    public static final MapCodec<CableBlock> CODEC = simpleCodec(CableBlock::new);
    /** In the order of {@link Direction#values()}. */
    private static final EnumProperty<?>[] SIDES = Arrays.stream(Direction.values())
        .map(direction -> EnumProperty.create(direction.getName(), CableSide.class)).toArray(EnumProperty[]::new);

    /** A dye colours the rails, to tell lines apart. It changes nothing to what joins or moves. */
    public static final BooleanProperty PAINTED = BooleanProperty.create("painted");

    private final Map<BlockState, VoxelShape> shapes;

    public CableBlock(Properties properties) {
        super(properties);
        BlockState state = stateDefinition.any().setValue(PAINTED, false);
        for (Direction direction : Direction.values()) {
            state = state.setValue(side(direction), CableSide.NONE);
        }
        registerDefaultState(state);
        shapes = getShapeForEachState(CableBlock::shape);
    }

    @SuppressWarnings("unchecked")
    public static EnumProperty<CableSide> side(Direction direction) {
        return (EnumProperty<CableSide>) SIDES[direction.ordinal()];
    }

    static int machineSides(BlockState state) {
        int mask = 0;
        for (Direction direction : Direction.values()) {
            if (state.getValue(side(direction)).isMachine()) {
                mask |= 1 << direction.ordinal();
            }
        }
        return mask;
    }

    @Override
    protected MapCodec<CableBlock> codec() {
        return CODEC;
    }

    private static CableSide joined(LevelAccessor level, BlockPos pos, Direction direction, CableSide current) {
        BlockPos next = pos.relative(direction);
        Block neighbour = level.getBlockState(next).getBlock();
        if (neighbour instanceof CableBlock || neighbour instanceof RelayBlock) {
            return CableSide.PIPE;
        }
        if (level instanceof Level loaded && !loaded.getBlockState(next).isAir()
            && (offers(loaded, next, Capabilities.ItemHandler.BLOCK, direction.getOpposite())
                || offers(loaded, next, Capabilities.EnergyStorage.BLOCK, direction.getOpposite())
                || offers(loaded, next, Capabilities.FluidHandler.BLOCK, direction.getOpposite())
                || MekanismBridge.LOADED && offers(loaded, next, MekanismBridge.capability(), direction.getOpposite()))) {
            return current.isMachine() ? current : CableSide.MACHINE;
        }
        return CableSide.NONE;
    }

    /**
     * A block that stores something through any of its faces is joined by all of them: the cable finds its way in, see
     * {@link CableEnd}.
     */
    private static <T> boolean offers(Level level, BlockPos pos, BlockCapability<T, Direction> capability, Direction face) {
        if (level.getCapability(capability, pos, face) != null || level.getCapability(capability, pos, null) != null) {
            return true;
        }
        for (Direction other : Direction.values()) {
            if (other != face && level.getCapability(capability, pos, other) != null) {
                return true;
            }
        }
        return false;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        for (Direction direction : Direction.values()) {
            state = state.setValue(side(direction), joined(context.getLevel(), context.getClickedPos(), direction, CableSide.NONE));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state.setValue(side(direction), joined(level, pos, direction, state.getValue(side(direction))));
    }

    private static VoxelShape shape(BlockState state) {
        VoxelShape shape = Block.box(6, 6, 6, 10, 10, 10);
        for (Direction direction : Direction.values()) {
            CableSide side = state.getValue(side(direction));
            if (side != CableSide.NONE) {
                shape = Shapes.or(shape, towards(direction, 4, 6));
                if (side.isMachine()) {
                    shape = Shapes.or(shape, towards(direction, 6, side == CableSide.PULL ? 4 : 2));
                }
            }
        }
        return shape;
    }

    /** A square bar centred on one face, {@code depth} pixels in from the edge of the block. */
    private static VoxelShape towards(Direction direction, int width, int depth) {
        double low = 8 - width / 2.0;
        double high = 8 + width / 2.0;
        boolean positive = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        double from = positive ? 16 - depth : 0;
        double to = positive ? 16 : depth;
        return switch (direction.getAxis()) {
            case X -> Block.box(from, low, low, to, high, high);
            case Y -> Block.box(low, from, low, high, to, high);
            case Z -> Block.box(low, low, from, high, high, to);
        };
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state);
    }

    /** Right click on a connection opens it. With an empty hand, anywhere on a pipe that has only one. */
    /**
     * The connection clicked: the arm under the pointer, or else, with {@code guess}, the only machine of the cable. Null
     * when there is none.
     */
    @Nullable
    static Direction aimedMachine(BlockState state, BlockPos pos, Vec3 at, boolean guess) {
        Vec3 local = at.subtract(Vec3.atCenterOf(pos));
        Direction aimed = Direction.getNearest(local.x, local.y, local.z);
        if (state.getValue(side(aimed)).isMachine()) {
            return aimed;
        }
        int mask = machineSides(state);
        return guess && Integer.bitCount(mask) == 1 ? Direction.values()[Integer.numberOfTrailingZeros(mask)] : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        Direction aimed = aimedMachine(state, pos, hit.getLocation(), player.getMainHandItem().isEmpty());
        if (aimed == null) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof CableBlockEntity pipe) {
            Direction side = aimed;
            player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new CableMenu(id, inventory, pipe, side), getName()), pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        DyeColor color = stack.getItem() instanceof DyeItem dye ? dye.getDyeColor() : null;
        boolean washing = stack.is(Items.WATER_BUCKET) && state.getValue(PAINTED);
        if (color == null && !washing || !player.mayBuild()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        // The dye and the water are kept: colouring is only a way to find a line again
        if (!level.isClientSide) {
            paint(level, pos, color);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Server side. Null gives the pipe its own colour back. */
    public static void paint(Level level, BlockPos pos, @Nullable DyeColor color) {
        BlockState state = level.getBlockState(pos);
        if (color != null) {
            level.setBlock(pos, state.setValue(PAINTED, true), Block.UPDATE_CLIENTS);
        }
        if (level.getBlockEntity(pos) instanceof CableBlockEntity pipe) {
            pipe.setColor(color);
        }
        if (color == null) {
            level.setBlock(pos, state.setValue(PAINTED, false), Block.UPDATE_CLIENTS);
        }
    }

    private static boolean needsEntity(BlockState state) {
        return state.getValue(PAINTED) || machineSides(state) != 0;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return needsEntity(state) ? new CableBlockEntity(pos, state) : null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != PeloteContent.PIPE_ENTITY.get() || machineSides(state) == 0) {
            return null;
        }
        return (BlockEntityTicker<T>) (BlockEntityTicker<CableBlockEntity>) CableBlockEntity::serverTick;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (!oldState.is(this)) {
            CableNetworks.forgetLevel(level);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!newState.is(this)) {
            CableNetworks.forgetLevel(level);
            if (level.getBlockEntity(pos) instanceof CableBlockEntity pipe) {
                pipe.forget(0);
            }
        } else {
            if (machineSides(state) != machineSides(newState)) {
                CableNetworks.forgetLevel(level);
                if (level.getBlockEntity(pos) instanceof CableBlockEntity pipe) {
                    pipe.forget(machineSides(newState));
                }
            }
            if (!needsEntity(newState)) {
                level.removeBlockEntity(pos);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SIDES).add(PAINTED);
    }
}
