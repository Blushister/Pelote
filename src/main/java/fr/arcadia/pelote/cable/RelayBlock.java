package fr.arcadia.pelote.cable;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

/**
 * Joins the cables that touch it to those of every relay of the same owner and frequency, in any dimension, as if they
 * were one network, as far as their tiers allow. It holds nothing and has no tick; both ends have to be loaded.
 */
public final class RelayBlock extends Block implements EntityBlock {
    public static final MapCodec<RelayBlock> CODEC = simpleCodec(RelayBlock::new);
    /** The cage, and a collar reaching each face for the cables. */
    private static final VoxelShape SHAPE = Shapes.or(Block.box(2, 2, 2, 14, 14, 14), Block.box(5, 5, 0, 11, 11, 16),
        Block.box(5, 0, 5, 11, 16, 11), Block.box(0, 5, 5, 16, 11, 11));

    /** Only for the model: the block entity is what decides. */
    public static final EnumProperty<Tier> TIER = EnumProperty.create("tier", Tier.class);

    public RelayBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TIER, Tier.BASIC));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TIER);
    }

    @Override
    protected MapCodec<RelayBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RelayBlockEntity(pos, state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel server && placer instanceof Player player
            && level.getBlockEntity(pos) instanceof RelayBlockEntity relay) {
            String refusal = refusal(server, pos, player.getUUID());
            if (refusal == null) {
                relay.tune(player.getUUID(), "");
            } else {
                player.displayClientMessage(Component.translatable(refusal), true);
                level.destroyBlock(pos, !player.hasInfiniteMaterials());
            }
        }
    }

    /** Why one more node cannot be placed, on the default frequency, or null. */
    private static String refusal(ServerLevel level, BlockPos pos, UUID owner) {
        int perPlayer = PeloteConfig.NODES_PER_PLAYER.get();
        if (perPlayer > 0 && NodeRegistry.count(level, pos, owner, null) >= perPlayer) {
            return "pelote.cable.relay.too_many";
        }
        int perFrequency = PeloteConfig.NODES_PER_FREQUENCY.get();
        return perFrequency > 0 && NodeRegistry.count(level, pos, owner, "") >= perFrequency
            ? "pelote.cable.relay.frequency_full" : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof RelayBlockEntity relay) {
            if (relay.mayTune(player)) {
                // Sneaking takes the upgrade back
                if (player.isSecondaryUseActive() && relay.tier() != Tier.BASIC) {
                    UpgradeItem.give(player, relay.tier());
                    relay.setTier(Tier.BASIC);
                    player.displayClientMessage(Component.translatable("pelote.cable.tier.set", Tier.BASIC.label()), true);
                    return InteractionResult.CONSUME;
                }
                PacketDistributor.sendToPlayer(server, RelayPayload.of(relay, true));
            } else {
                player.displayClientMessage(Component.translatable("pelote.cable.relay.not_yours"), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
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
            if (level instanceof ServerLevel server) {
                NodeRegistry.remove(server, pos);
                if (level.getBlockEntity(pos) instanceof RelayBlockEntity relay && relay.tier() != Tier.BASIC) {
                    Block.popResource(level, pos, new ItemStack(relay.tier().upgrade()));
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
