package fr.arcadia.pelote.cable;

import fr.arcadia.pelote.Pelote;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** One reading of the probe, for the player who asked. */
public record ProbePayload(List<BlockPos> cables, List<Connection> connections) implements CustomPacketPayload {
    public static final int MAX_CABLES = 4096;
    public static final int MAX_CONNECTIONS = 512;

    /** @param feeds the places, in the list of connections, of those this one sends to */
    public record Connection(BlockPos pipe, Direction side, ProbeState state, Cargo cargo, List<Integer> feeds, String label) {
    }

    public static final Type<ProbePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Pelote.MOD_ID, "probe"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ProbePayload> CODEC = StreamCodec.of(ProbePayload::write, ProbePayload::read);

    private static void write(RegistryFriendlyByteBuf buffer, ProbePayload payload) {
        buffer.writeCollection(payload.cables, (out, pos) -> out.writeBlockPos(pos));
        buffer.writeCollection(payload.connections, (out, connection) -> {
            out.writeBlockPos(connection.pipe);
            out.writeEnum(connection.side);
            out.writeEnum(connection.state);
            out.writeEnum(connection.cargo);
            out.writeCollection(connection.feeds, FriendlyByteBuf::writeVarInt);
            out.writeUtf(connection.label);
        });
    }

    private static ProbePayload read(RegistryFriendlyByteBuf buffer) {
        List<BlockPos> cables = buffer.readList(in -> in.readBlockPos());
        List<Connection> connections = buffer.readList(in -> new Connection(in.readBlockPos(), in.readEnum(Direction.class),
            in.readEnum(ProbeState.class), in.readEnum(Cargo.class), in.readList(FriendlyByteBuf::readVarInt), in.readUtf()));
        return new ProbePayload(cables, connections);
    }

    @Override
    public Type<ProbePayload> type() {
        return TYPE;
    }
}
