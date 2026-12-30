package fr.arcadia.pelote.cable;

import fr.arcadia.pelote.Pelote;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * What the window of a relay shows, sent to who may tune it.
 *
 * @param opening  true after a right click, false to refresh a window already open
 * @param linked   how many other loaded relays share the frequency
 * @param partners the first of them
 * @param tier     the tier of this node
 */
public record RelayPayload(BlockPos pos, String frequency, int linked, List<GlobalPos> partners, Tier tier, boolean opening)
    implements CustomPacketPayload {
    public static final int MAX_PARTNERS = 5;
    public static final Type<RelayPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Pelote.MOD_ID, "relay"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RelayPayload> CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, RelayPayload::pos,
        ByteBufCodecs.stringUtf8(TextEntry.MAX_LENGTH), RelayPayload::frequency,
        ByteBufCodecs.VAR_INT, RelayPayload::linked,
        GlobalPos.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_PARTNERS)), RelayPayload::partners,
        ByteBufCodecs.idMapper(id -> Tier.values()[id], Tier::ordinal), RelayPayload::tier,
        ByteBufCodecs.BOOL, RelayPayload::opening,
        RelayPayload::new);

    static RelayPayload of(RelayBlockEntity relay, boolean opening) {
        List<RelayBlockEntity> partners = relay.partners();
        return new RelayPayload(relay.getBlockPos(), relay.frequency(), partners.size(), partners.stream().limit(MAX_PARTNERS)
            .map(other -> GlobalPos.of(other.getLevel().dimension(), other.getBlockPos())).toList(), relay.tier(), opening);
    }

    @Override
    public Type<RelayPayload> type() {
        return TYPE;
    }
}
