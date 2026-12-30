package fr.arcadia.pelote.cable;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/** Right click on a cable: the server reads its network once and the client draws it, see {@link ProbeOverlay}. */
public final class NetworkProbeItem extends Item {
    /** A reading walks the whole network: not at every tick of a held click. */
    private static final int COOLDOWN_TICKS = 10;

    public NetworkProbeItem(Properties properties) {
        super(properties);
    }

    /** Before the block, so that a connection does not open its window instead. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        if (!(level.getBlockState(context.getClickedPos()).getBlock() instanceof CableBlock)) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server && context.getPlayer() instanceof ServerPlayer player
            && !player.getCooldowns().isOnCooldown(this)) {
            player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
            PacketDistributor.sendToPlayer(player, CableDiagnosis.of(server, context.getClickedPos()));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("pelote.cable.probe.help").withColor(0x8A8F99));
    }
}
