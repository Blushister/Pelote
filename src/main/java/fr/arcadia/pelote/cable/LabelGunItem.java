package fr.arcadia.pelote.cable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Optional;

/**
 * Names connections, so that two chests of a network can be told apart. Right click in the air writes the name the gun
 * holds, right click a connection sticks it on, sneak and right click takes it off.
 */
public final class LabelGunItem extends Item {
    private static final String LABEL = "label";

    public LabelGunItem(Properties properties) {
        super(properties);
    }

    public static String label(ItemStack stack) {
        return TextEntry.cut(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString(LABEL));
    }

    public static void load(ItemStack stack, String label) {
        CompoundTag data = new CompoundTag();
        data.putString(LABEL, label);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            PacketDistributor.sendToPlayer(server, new OpenTextPayload(label(stack)));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        if (player == null || !(level.getBlockState(pos).getBlock() instanceof CableBlock)) {
            return InteractionResult.PASS;
        }
        Direction side = CableBlock.aimedMachine(level.getBlockState(pos), pos, context.getClickLocation(), true);
        if (side == null) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof CableBlockEntity pipe)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!player.mayBuild() || !level.mayInteract(player, pos)) {
            return InteractionResult.CONSUME;
        }
        String label = player.isSecondaryUseActive() ? "" : label(stack);
        if (label.isEmpty() && !player.isSecondaryUseActive()) {
            say(player, Component.translatable("pelote.cable.label.empty"));
            return InteractionResult.CONSUME;
        }
        pipe.end(side).setLabel(label);
        say(player, label.isEmpty() ? Component.translatable("pelote.cable.label.removed")
            : Component.translatable("pelote.cable.label.stuck", label));
        // The names of the whole network, drawn while the gun is in hand
        if (player instanceof ServerPlayer server && level instanceof ServerLevel serverLevel) {
            PacketDistributor.sendToPlayer(server, CableDiagnosis.of(serverLevel, pos));
        }
        return InteractionResult.CONSUME;
    }

    private static void say(Player player, Component words) {
        player.displayClientMessage(words, true);
        player.level().playSound(null, player.blockPosition(), SoundEvents.UI_LOOM_TAKE_RESULT, SoundSource.PLAYERS, 0.8F, 1.3F);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        String label = label(stack);
        if (!label.isEmpty()) {
            lines.add(Component.translatable("pelote.cable.label.holds", label).withColor(0xF09A2B));
        }
        lines.add(Component.translatable("pelote.cable.label.help").withColor(0x8A8F99));
    }
}
