package fr.arcadia.pelote.cable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.Map;

/** Holds the settings of the connections of a pipe that touches a machine, and the colour of a dyed one. */
public final class CableBlockEntity extends BlockEntity {
    private final Map<Direction, CableEnd> ends = new EnumMap<>(Direction.class);

    @Nullable
    private DyeColor color;
    /** On the client only: the tier of each face, two bits each. */
    private int shownTiers;

    public CableBlockEntity(BlockPos pos, BlockState state) {
        super(PeloteContent.PIPE_ENTITY.get(), pos, state);
    }

    @Nullable
    public DyeColor color() {
        return color;
    }

    void setColor(@Nullable DyeColor color) {
        this.color = color;
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** The colour and the tiers are all the client draws; the settings stay on the server. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putByte("color", (byte) (color == null ? -1 : color.getId()));
        int tiers = 0;
        for (Map.Entry<Direction, CableEnd> end : ends.entrySet()) {
            tiers |= end.getValue().tier().ordinal() << 2 * end.getKey().ordinal();
        }
        tag.putInt("tiers", tiers);
        return tag;
    }

    /** Client side. */
    Tier shownTier(Direction side) {
        return Tier.values()[shownTiers >> 2 * side.ordinal() & 3];
    }

    void tiersChanged() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        super.onDataPacket(connection, packet, registries);
        // The tint is part of the chunk mesh: it has to be rebuilt
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
    }

    /** The connection towards {@code side}, which must lead to a machine. */
    public CableEnd end(Direction side) {
        return ends.computeIfAbsent(side, key -> new CableEnd(this, key));
    }

    boolean connects(Direction side) {
        return getBlockState().getValue(CableBlock.side(side)).isMachine();
    }

    /** Drops the settings of the connections that left the mask of machine sides. */
    void forget(int machineSides) {
        ends.entrySet().removeIf(entry -> {
            boolean gone = (machineSides & 1 << entry.getKey().ordinal()) == 0;
            if (gone && entry.getValue().tier() != Tier.BASIC) {
                Block.popResource(level, worldPosition, new ItemStack(entry.getValue().tier().upgrade()));
            }
            return gone;
        });
        setChanged();
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, CableBlockEntity pipe) {
        for (Direction side : Direction.values()) {
            if (pipe.connects(side)) {
                pipe.end(side).tick();
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ends.forEach((side, end) -> {
            CompoundTag saved = end.save(registries);
            // Not one of the settings: copying a connection must not copy its name
            if (!end.label().isEmpty()) {
                saved.putString("label", end.label());
            }
            if (end.tier() != Tier.BASIC) {
                saved.putString("tier", end.tier().key());
            }
            tag.put(side.getName(), saved);
        });
        if (color != null) {
            tag.putByte("color", (byte) color.getId());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int id = tag.contains("color") ? tag.getByte("color") : -1;
        color = id < 0 ? null : DyeColor.byId(id);
        shownTiers = tag.getInt("tiers");
        for (Direction side : Direction.values()) {
            if (tag.contains(side.getName())) {
                end(side).load(tag.getCompound(side.getName()), registries);
                end(side).label = TextEntry.cut(tag.getCompound(side.getName()).getString("label"));
                end(side).tier = Tier.byKey(tag.getCompound(side.getName()).getString("tier"));
            }
        }
    }
}
