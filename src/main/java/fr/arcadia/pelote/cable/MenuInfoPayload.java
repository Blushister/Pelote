package fr.arcadia.pelote.cable;

import fr.arcadia.pelote.Pelote;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

import java.util.List;
import java.util.Optional;

/**
 * What the window shows and the client cannot read itself: the name of the connection looked at, and the machine each
 * filter slot sends to, which may be out of its sight or in another dimension.
 */
public record MenuInfoPayload(int containerId, String label, List<Optional<Destination>> destinations)
    implements CustomPacketPayload {

    /** @param away in blocks; -1 when in another dimension */
    public record Destination(Block machine, String label, int away) {
        static final StreamCodec<RegistryFriendlyByteBuf, Destination> CODEC = StreamCodec.composite(
            ByteBufCodecs.registry(Registries.BLOCK), Destination::machine,
            ByteBufCodecs.stringUtf8(TextEntry.MAX_LENGTH), Destination::label,
            ByteBufCodecs.INT, Destination::away,
            Destination::new);
    }

    public static final Type<MenuInfoPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Pelote.MOD_ID, "menu_info"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MenuInfoPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, MenuInfoPayload::containerId,
        ByteBufCodecs.stringUtf8(TextEntry.MAX_LENGTH), MenuInfoPayload::label,
        ByteBufCodecs.optional(Destination.CODEC).apply(ByteBufCodecs.list(CableFilter.SLOTS)), MenuInfoPayload::destinations,
        MenuInfoPayload::new);

    @Override
    public Type<MenuInfoPayload> type() {
        return TYPE;
    }
}
