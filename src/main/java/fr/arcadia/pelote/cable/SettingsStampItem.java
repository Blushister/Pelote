package fr.arcadia.pelote.cable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

/** Carries the settings of one connection: sneak and right click takes them, right click puts them on another. */
public final class SettingsStampItem extends Item {
    private static final String SETTINGS = "settings";
    private static final String FROM = "from";

    public SettingsStampItem(Properties properties) {
        super(properties);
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
        if (player.isSecondaryUseActive()) {
            take(stack, pipe.end(side), player);
        } else if (player.mayBuild() && level.mayInteract(player, pos)) {
            apply(stack, pipe.end(side), player);
        }
        return InteractionResult.CONSUME;
    }

    private static void take(ItemStack stack, CableEnd end, Player player) {
        Component machine = player.level().getBlockState(end.machinePos()).getBlock().getName();
        CompoundTag data = new CompoundTag();
        data.put(SETTINGS, end.save(player.registryAccess()));
        data.putString(FROM, Component.Serializer.toJson(machine, player.registryAccess()));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        say(player, Component.translatable("pelote.cable.stamp.copied", machine));
    }

    private static void apply(ItemStack stack, CableEnd end, Player player) {
        CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!data.contains(SETTINGS)) {
            say(player, Component.translatable("pelote.cable.stamp.empty"));
            return;
        }
        end.paste(data.getCompound(SETTINGS), player.registryAccess());
        say(player, Component.translatable("pelote.cable.stamp.pasted"));
    }

    /** Above the hotbar, with the thud of the stamp. */
    private static void say(Player player, Component words) {
        player.displayClientMessage(words, true);
        player.level().playSound(null, player.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 0.8F, 1.0F);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        Component from = data.contains(FROM) && context.registries() != null
            ? Component.Serializer.fromJson(data.getString(FROM), context.registries()) : null;
        if (from != null) {
            lines.add(Component.translatable("pelote.cable.stamp.holds", from).withColor(0xF09A2B));
        }
        lines.add(Component.translatable("pelote.cable.stamp.help").withColor(0x8A8F99));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(DataComponents.CUSTOM_DATA);
    }
}
