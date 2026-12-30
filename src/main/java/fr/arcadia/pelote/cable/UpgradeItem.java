package fr.arcadia.pelote.cable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Put on a connection or a node, it raises it to its tier; the upgrade that was there comes back. */
public final class UpgradeItem extends Item {
    private final Tier tier;

    public UpgradeItem(Tier tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        BlockState state = level.getBlockState(pos);
        if (player == null || !player.mayBuild()) {
            return InteractionResult.PASS;
        }
        Direction side = null;
        if (state.getBlock() instanceof CableBlock) {
            side = CableBlock.aimedMachine(state, pos, context.getClickLocation(), true);
            if (side == null) {
                return InteractionResult.PASS;
            }
        } else if (!(state.getBlock() instanceof RelayBlock)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        Tier before;
        if (level.getBlockEntity(pos) instanceof CableBlockEntity pipe) {
            CableEnd end = pipe.end(side);
            before = end.tier();
            if (before == tier) {
                return InteractionResult.CONSUME;
            }
            end.setTier(tier);
        } else if (level.getBlockEntity(pos) instanceof RelayBlockEntity relay && relay.mayTune(player)) {
            before = relay.tier();
            if (before == tier) {
                return InteractionResult.CONSUME;
            }
            relay.setTier(tier);
        } else {
            return InteractionResult.CONSUME;
        }
        stack.consume(1, player);
        give(player, before);
        player.displayClientMessage(Component.translatable("pelote.cable.tier.set", tier.label()), true);
        return InteractionResult.CONSUME;
    }

    /** Hands a removed upgrade back. */
    static void give(Player player, Tier removed) {
        if (removed != Tier.BASIC && !player.hasInfiniteMaterials()) {
            player.getInventory().placeItemBackInInventory(new ItemStack(removed.upgrade()));
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        TierStats stats = tier.stats();
        for (Cargo cargo : Cargo.values()) {
            if (cargo != Cargo.CHEMICAL || MekanismBridge.LOADED) {
                tooltip.add(Component.translatable("pelote.cable.tier.line", cargo.label(), Amounts.of(cargo, stats.batch(cargo)))
                    .withStyle(ChatFormatting.GRAY));
            }
        }
        Component range = stats.dimensions() ? Component.translatable("pelote.cable.range.dimensions")
            : stats.range() < 0 ? Component.translatable("pelote.cable.range.unlimited")
            : Component.translatable("pelote.cable.range.blocks", stats.range());
        tooltip.add(Component.translatable("pelote.cable.tier.node", range).withStyle(ChatFormatting.GRAY));
    }
}
