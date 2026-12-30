package fr.arcadia.pelote.cable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Every placed node, loaded or not, with its owner and frequency: what the limits of a server count. */
final class NodeRegistry extends SavedData {
    private record Entry(UUID owner, String frequency) {
    }

    private static final Factory<NodeRegistry> FACTORY = new Factory<>(NodeRegistry::new, NodeRegistry::load);

    private final Map<GlobalPos, Entry> nodes = new HashMap<>();

    static NodeRegistry of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "pelote_nodes");
    }

    static void put(ServerLevel level, BlockPos pos, UUID owner, String frequency) {
        NodeRegistry registry = of(level.getServer());
        registry.nodes.put(GlobalPos.of(level.dimension(), pos.immutable()), new Entry(owner, frequency));
        registry.setDirty();
    }

    static void remove(ServerLevel level, BlockPos pos) {
        NodeRegistry registry = of(level.getServer());
        if (registry.nodes.remove(GlobalPos.of(level.dimension(), pos)) != null) {
            registry.setDirty();
        }
    }

    /** The nodes of a player other than the one at {@code except}; {@code frequency} null counts them all. */
    static int count(ServerLevel level, BlockPos except, UUID owner, String frequency) {
        NodeRegistry registry = of(level.getServer());
        GlobalPos ignored = GlobalPos.of(level.dimension(), except);
        int count = 0;
        for (Iterator<Map.Entry<GlobalPos, Entry>> each = registry.nodes.entrySet().iterator(); each.hasNext(); ) {
            Map.Entry<GlobalPos, Entry> node = each.next();
            ServerLevel at = level.getServer().getLevel(node.getKey().dimension());
            // Removed by a command or an editor, which no block heard of
            if (at != null && at.isLoaded(node.getKey().pos()) && !(at.getBlockState(node.getKey().pos()).getBlock() instanceof RelayBlock)) {
                each.remove();
                registry.setDirty();
            } else if (!node.getKey().equals(ignored) && node.getValue().owner().equals(owner)
                && (frequency == null || node.getValue().frequency().equals(frequency))) {
                count++;
            }
        }
        return count;
    }

    private static NodeRegistry load(CompoundTag tag, HolderLookup.Provider registries) {
        NodeRegistry registry = new NodeRegistry();
        for (Tag each : tag.getList("nodes", Tag.TAG_COMPOUND)) {
            CompoundTag node = (CompoundTag) each;
            ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(node.getString("dimension")));
            registry.nodes.put(GlobalPos.of(dimension, BlockPos.of(node.getLong("pos"))),
                new Entry(node.getUUID("owner"), node.getString("frequency")));
        }
        return registry;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        nodes.forEach((at, entry) -> {
            CompoundTag node = new CompoundTag();
            node.putString("dimension", at.dimension().location().toString());
            node.putLong("pos", at.pos().asLong());
            node.putUUID("owner", entry.owner());
            node.putString("frequency", entry.frequency());
            list.add(node);
        });
        tag.put("nodes", list);
        return tag;
    }
}
