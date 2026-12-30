package fr.arcadia.pelote.cable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The owner and frequency of a relay, and the list of the loaded ones. Server thread only for the list. */
public final class RelayBlockEntity extends BlockEntity {
    private record Link(UUID owner, String frequency) {
    }

    private static final Map<Link, Set<RelayBlockEntity>> LOADED = new HashMap<>();

    /** Null for a relay no player placed: it links to nothing. */
    @Nullable
    private UUID owner;
    private String frequency = "";
    private Tier tier = Tier.BASIC;

    public RelayBlockEntity(BlockPos pos, BlockState state) {
        super(PeloteContent.RELAY_ENTITY.get(), pos, state);
    }

    @Nullable
    public UUID owner() {
        return owner;
    }

    public String frequency() {
        return frequency;
    }

    public Tier tier() {
        return tier;
    }

    public void setTier(Tier tier) {
        this.tier = tier;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.setBlock(worldPosition, getBlockState().setValue(RelayBlock.TIER, tier), Block.UPDATE_CLIENTS);
            CableNetworks.forgetLevel(level);
        }
    }

    /** Both nodes have to allow the distance, or the change of dimension. */
    private boolean reaches(RelayBlockEntity other) {
        TierStats mine = tier.stats();
        TierStats theirs = other.tier.stats();
        if (other.level != level) {
            return mine.dimensions() && theirs.dimensions();
        }
        double distance = Math.sqrt(worldPosition.distSqr(other.worldPosition));
        return within(distance, mine.range()) && within(distance, theirs.range());
    }

    private static boolean within(double distance, int range) {
        return range < 0 || distance <= range;
    }

    boolean mayTune(Player player) {
        return player.getUUID().equals(owner) || player.hasPermissions(2);
    }

    public void tune(@Nullable UUID owner, String frequency) {
        unlist();
        this.owner = owner;
        this.frequency = frequency;
        list();
        setChanged();
        if (owner != null && level instanceof ServerLevel server) {
            NodeRegistry.put(server, worldPosition, owner, frequency);
        }
    }

    /** The other loaded relays this one is linked to. */
    List<RelayBlockEntity> partners() {
        if (owner == null) {
            return List.of();
        }
        return LOADED.getOrDefault(new Link(owner, frequency), Set.of()).stream()
            .filter(other -> other != this && !other.isRemoved() && reaches(other)).toList();
    }

    private void list() {
        if (owner != null && level != null && !level.isClientSide) {
            LOADED.computeIfAbsent(new Link(owner, frequency), link -> new LinkedHashSet<>()).add(this);
        }
    }

    private void unlist() {
        if (owner != null) {
            Link link = new Link(owner, frequency);
            Set<RelayBlockEntity> relays = LOADED.get(link);
            if (relays != null && relays.remove(this) && relays.isEmpty()) {
                LOADED.remove(link);
            }
        }
    }

    static void forgetAll() {
        LOADED.clear();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        list();
    }

    /** Also how a chunk that unloads drops its block entities. */
    @Override
    public void setRemoved() {
        unlist();
        super.setRemoved();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (owner != null) {
            tag.putUUID("owner", owner);
        }
        tag.putString("frequency", frequency);
        tag.putString("tier", tier.key());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        unlist();
        owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
        frequency = TextEntry.cut(tag.getString("frequency"));
        tier = Tier.byKey(tag.getString("tier"));
        list();
    }
}
