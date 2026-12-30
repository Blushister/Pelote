package fr.arcadia.pelote.cable;

import fr.arcadia.pelote.Pelote;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * One capsule to draw: the pipes it goes through, the face it comes out of and the face it goes into. Sent as the first
 * position and one byte per step, so a long line stays a small packet.
 */
public record CapsulePayload(Cargo cargo, List<BlockPos> route, Direction from, Direction to) implements CustomPacketPayload {
    public static final int MAX_PIPES = 256;
    public static final Type<CapsulePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Pelote.MOD_ID, "capsule"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CapsulePayload> CODEC = StreamCodec.of(CapsulePayload::write, CapsulePayload::read);

    private static void write(RegistryFriendlyByteBuf buffer, CapsulePayload payload) {
        buffer.writeEnum(payload.cargo);
        buffer.writeEnum(payload.from);
        buffer.writeEnum(payload.to);
        buffer.writeBlockPos(payload.route.getFirst());
        buffer.writeVarInt(payload.route.size() - 1);
        for (int i = 1; i < payload.route.size(); i++) {
            BlockPos step = payload.route.get(i).subtract(payload.route.get(i - 1));
            buffer.writeByte(Direction.fromDelta(step.getX(), step.getY(), step.getZ()).ordinal());
        }
    }

    private static CapsulePayload read(RegistryFriendlyByteBuf buffer) {
        Cargo cargo = buffer.readEnum(Cargo.class);
        Direction from = buffer.readEnum(Direction.class);
        Direction to = buffer.readEnum(Direction.class);
        BlockPos pos = buffer.readBlockPos();
        int steps = Math.min(buffer.readVarInt(), MAX_PIPES - 1);
        List<BlockPos> route = new ArrayList<>(steps + 1);
        route.add(pos);
        for (int i = 0; i < steps; i++) {
            pos = pos.relative(Direction.from3DDataValue(buffer.readByte()));
            route.add(pos);
        }
        return new CapsulePayload(cargo, route, from, to);
    }

    @Override
    public Type<CapsulePayload> type() {
        return TYPE;
    }
}
