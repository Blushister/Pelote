package fr.arcadia.pelote.cable;

import fr.arcadia.pelote.Pelote;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Asks the client to write the name the label gun holds. */
public record OpenTextPayload(String text) implements CustomPacketPayload {
    public static final Type<OpenTextPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Pelote.MOD_ID, "open_text"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenTextPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.stringUtf8(TextEntry.MAX_LENGTH), OpenTextPayload::text,
        OpenTextPayload::new);

    @Override
    public Type<OpenTextPayload> type() {
        return TYPE;
    }
}
