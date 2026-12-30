package fr.arcadia.pelote.cable;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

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
        private final List<BlockPos> relays = new ArrayList<>();
        private final Level level;

        private Network(Level level, BlockPos start) {
            this.level = level;
            members = walk(level, start, chunks);
            for (BlockPos pos : members.keySet()) {
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() instanceof RelayBlock) {
                    relays.add(pos);
                    // Not by block entity: a dyed pipe has one too
                } else if (CableBlock.machineSides(state) != 0) {
                    ends.add(pos);
                }
            }
        }

        Level level() {
            return level;
        }

        /** Every cable of the network, from the one asked about. */
        java.util.Set<BlockPos> cables(Level level, BlockPos from) {
            return walk(level, from, new LongOpenHashSet()).keySet();
        }

        List<BlockPos> ends() {
            return ends;
        }

        /** The pipes from one to the other, both included, by the shortest way. */
        List<BlockPos> route(BlockPos from, BlockPos to) {
            Map<BlockPos, BlockPos> back = routes.computeIfAbsent(from, start -> walk(level, start, new LongOpenHashSet()));
            List<BlockPos> route = new ArrayList<>();
            for (BlockPos pos = to; pos != null; pos = back.get(pos)) {
                route.add(pos);
            }
            return route.reversed();
        }
    }

    /**
     * A network that relays join to another one.
     *
     * @param entry  the relay of this network the others arrive by
     * @param exit   the relay of the first network that leads here
     * @param behind the length of the networks crossed in between
     */
    record Reach(Network network, BlockPos entry, BlockPos exit, int behind) {
    }

    /** Every other network the relays of this one lead to, the closest hops first, each once. */
    static List<Reach> reaches(Network home) {
        List<Reach> found = new ArrayList<>();
        Set<Network> seen = new HashSet<>();
        seen.add(home);
        for (BlockPos relay : home.relays) {
            beyond(home, relay, seen, found, relay, 0);
        }
        for (int i = 0; i < found.size(); i++) {
            Reach reach = found.get(i);
            for (BlockPos relay : reach.network().relays) {
                beyond(reach.network(), relay, seen, found, reach.exit(),
                    reach.behind() + reach.network().route(reach.entry(), relay).size());
            }
        }
        return found;
    }

    private static void beyond(Network from, BlockPos relay, Set<Network> seen, List<Reach> found, BlockPos exit, int behind) {
        if (from.level.getBlockEntity(relay) instanceof RelayBlockEntity entity) {
            for (RelayBlockEntity partner : entity.partners()) {
                Network network = of(partner.getLevel(), partner.getBlockPos());
                if (seen.add(network)) {
                    found.add(new Reach(network, partner.getBlockPos(), exit, behind));
                }
            }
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
            for (BlockPos member : network.relays) {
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

    private static boolean carries(BlockState state) {
        return state.getBlock() instanceof CableBlock || state.getBlock() instanceof RelayBlock;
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
                if (level.isLoaded(next) && carries(level.getBlockState(next)) && !back.containsKey(next)) {
                    back.put(next, pos);
                    open.add(next);
                }
            }
        }
        return back;
    }
}
