package fr.arcadia.pelote.cable;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;

/**
 * Which pipes are linked. A network is walked once, on first use, and kept until a pipe or connection changes or one of
 * its chunks loads or unloads. Server thread only.
 */
final class CableNetworks {
    static final class Network {
        /** The pipes that touch a machine. */
        private final List<BlockPos> ends = new ArrayList<>();
        /** Every pipe, with the step that leads to it from the first one walked. */
        private final Map<BlockPos, BlockPos> members;
        /** Includes the unloaded chunks at the edge: loading them must rebuild the network. */
        private final LongSet chunks = new LongOpenHashSet();
        /** One walk per sending pipe, made on its first batch. */
        private final Map<BlockPos, Map<BlockPos, BlockPos>> routes = new HashMap<>();

        private Network(Level level, BlockPos start) {
            members = walk(level, start, chunks);
            for (BlockPos pos : members.keySet()) {
                // Not by block entity: a dyed pipe has one too
                if (CableBlock.machineSides(level.getBlockState(pos)) != 0) {
                    ends.add(pos);
                }
            }
        }

        /** Every cable of the network, from the one asked about. */
        java.util.Set<BlockPos> cables(Level level, BlockPos from) {
            return walk(level, from, new LongOpenHashSet()).keySet();
        }

        List<BlockPos> ends() {
            return ends;
        }

        /** The pipes from one to the other, both included, by the shortest way. */
        List<BlockPos> route(Level level, BlockPos from, BlockPos to) {
            Map<BlockPos, BlockPos> back = routes.computeIfAbsent(from, start -> walk(level, start, new LongOpenHashSet()));
            List<BlockPos> route = new ArrayList<>();
            for (BlockPos pos = to; pos != null; pos = back.get(pos)) {
                route.add(pos);
            }
            return route.reversed();
        }
    }

    private static final Map<LevelAccessor, Map<BlockPos, Network>> BY_LEVEL = new HashMap<>();

    private CableNetworks() {
    }

    static Network of(Level level, BlockPos pipe) {
        Map<BlockPos, Network> networks = BY_LEVEL.computeIfAbsent(level, key -> new HashMap<>());
        Network network = networks.get(pipe);
        if (network == null) {
            network = new Network(level, pipe);
            for (BlockPos member : network.ends) {
                networks.put(member, network);
            }
        }
        return network;
    }

    static void forgetLevel(LevelAccessor level) {
        BY_LEVEL.remove(level);
    }

    static void forgetChunk(LevelAccessor level, ChunkPos chunk) {
        Map<BlockPos, Network> networks = BY_LEVEL.get(level);
        if (networks != null) {
            networks.values().removeIf(network -> network.chunks.contains(chunk.toLong()));
        }
    }

    /**
     * Breadth first, so each pipe remembers the previous step of a shortest way (null for the start). Never loads a
     * chunk: a line that leaves the loaded area stops there.
     */
    private static Map<BlockPos, BlockPos> walk(Level level, BlockPos start, LongSet chunks) {
        Map<BlockPos, BlockPos> back = new HashMap<>();
        Queue<BlockPos> open = new ArrayDeque<>();
        back.put(start, null);
        open.add(start);
        chunks.add(ChunkPos.asLong(start));
        while (!open.isEmpty()) {
            BlockPos pos = open.poll();
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                chunks.add(ChunkPos.asLong(next));
                if (level.isLoaded(next) && level.getBlockState(next).getBlock() instanceof CableBlock && !back.containsKey(next)) {
                    back.put(next, pos);
                    open.add(next);
                }
            }
        }
        return back;
    }
}
