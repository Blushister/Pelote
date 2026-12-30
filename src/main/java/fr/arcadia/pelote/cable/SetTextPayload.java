package fr.arcadia.pelote.cable;

import fr.arcadia.pelote.Pelote;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

/** The text the player wrote: the frequency of the relay at {@code relay}, or else the name of the gun. */
public record SetTextPayload(Optional<BlockPos> relay, String text) implements CustomPacketPayload {
    public static final Type<SetTextPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Pelote.MOD_ID, "set_text"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SetTextPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.optional(BlockPos.STREAM_CODEC), SetTextPayload::relay,
        ByteBufCodecs.stringUtf8(TextEntry.MAX_LENGTH), SetTextPayload::text,
        SetTextPayload::new);

    @Override
    public Type<SetTextPayload> type() {
        return TYPE;
    }
}
