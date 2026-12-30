package fr.arcadia.pelote.cable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server side of the text fields: nothing the client says is taken as is. */
public final class TextEntry {
    public static final int MAX_LENGTH = 24;

    private TextEntry() {
    }

    /** A saved name may have been edited by a command: the packets take no longer one. */
    static String cut(String text) {
        return text.length() <= MAX_LENGTH ? text : text.substring(0, MAX_LENGTH);
    }

    public static void accept(ServerPlayer player, SetTextPayload payload) {
        // No colour code and no control character
        String text = StringUtil.filterText(payload.text()).strip();
        if (payload.relay().isEmpty()) {
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack stack = player.getItemInHand(hand);
                if (stack.getItem() instanceof LabelGunItem) {
                    LabelGunItem.load(stack, text);
                    return;
                }
            }
            return;
        }
        BlockPos pos = payload.relay().get();
        if (player.distanceToSqr(pos.getCenter()) <= 64 && player.mayBuild() && player.level().mayInteract(player, pos)
            && player.level().getBlockEntity(pos) instanceof RelayBlockEntity relay && relay.mayTune(player)) {
            int most = PeloteConfig.NODES_PER_FREQUENCY.get();
            if (most > 0 && relay.owner() != null
                && NodeRegistry.count(player.serverLevel(), pos, relay.owner(), text) >= most) {
                player.displayClientMessage(Component.translatable("pelote.cable.relay.frequency_full"), true);
            } else {
                relay.tune(relay.owner(), text);
            }
            PacketDistributor.sendToPlayer(player, RelayPayload.of(relay, false));
        }
    }
}
