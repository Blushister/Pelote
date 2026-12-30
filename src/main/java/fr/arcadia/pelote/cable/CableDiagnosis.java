package fr.arcadia.pelote.cable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What the probe shows: the cables of a network and, for each connection, whether it works and why not. Computed when the
 * player asks, by simulating: nothing is tracked while the cables run and nothing moves.
 */
public final class CableDiagnosis {
    private CableDiagnosis() {
    }

    public static ProbePayload of(ServerLevel level, BlockPos start) {
        CableNetworks.Network network = CableNetworks.of(level, start);
        List<CableEnd> connections = new ArrayList<>();
        for (BlockPos pos : network.ends()) {
            if (level.getBlockEntity(pos) instanceof CableBlockEntity pipe) {
                for (Direction side : Direction.values()) {
                    if (pipe.connects(side)) {
                        connections.add(pipe.end(side));
                    }
                }
            }
        }
        List<ProbePayload.Connection> report = new ArrayList<>(connections.size());
        for (CableEnd end : connections) {
            report.add(read(end, network, connections));
        }
        List<BlockPos> cables = network.cables(level, start).stream().limit(ProbePayload.MAX_CABLES).toList();
        return new ProbePayload(cables, report.stream().limit(ProbePayload.MAX_CONNECTIONS).toList());
    }

    private static ProbePayload.Connection read(CableEnd end, CableNetworks.Network network, List<CableEnd> connections) {
        List<CableEnd.Peer> others = end.others(network);
        ProbeState state = null;
        Cargo about = Cargo.ITEMS;
        Set<Integer> feeds = new LinkedHashSet<>();
        for (Cargo cargo : Cargo.values()) {
            if (end.settings(cargo).mode() != PortMode.EXTRACT || handler(end, cargo) == null) {
                continue;
            }
            ProbeState found = sending(end, cargo, network, others, feeds, connections);
            if (state == null || found.ordinal() < state.ordinal()) {
                state = found;
                about = cargo;
            }
        }
        if (state == null) {
            state = receiving(end);
        }
        return new ProbePayload.Connection(end.pipePos(), end.side(), state, about, List.copyOf(feeds), end.label());
    }

    /** A connection that sends nothing: does it take something in, is it shut, or is there nothing to plug into? */
    private static ProbeState receiving(CableEnd end) {
        boolean off = true;
        boolean sends = false;
        boolean blocked = false;
        for (Cargo cargo : Cargo.values()) {
            CargoSettings of = end.settings(cargo);
            off &= of.mode() == PortMode.OFF;
            sends |= of.mode() == PortMode.EXTRACT;
            if (of.mode() == PortMode.INSERT && handler(end, cargo) != null) {
                if (of.redstone().allows(end.powered())) {
                    return ProbeState.RECEIVING;
                }
                blocked = true;
            }
        }
        return off ? ProbeState.OFF : blocked ? ProbeState.REDSTONE : sends ? ProbeState.NO_ACCESS : ProbeState.NO_ACCESS;
    }

    private static ProbeState sending(CableEnd end, Cargo cargo, CableNetworks.Network network, List<CableEnd.Peer> others,
                                      Set<Integer> feeds, List<CableEnd> connections) {
        if (!end.settings(cargo).redstone().allows(end.powered())) {
            return ProbeState.REDSTONE;
        }
        List<CableEnd.Target<Object>> targets = end.targets(cargo, network, others, other -> handler(other, cargo));
        // Those beyond a relay are not in the reading: nothing to draw towards them
        targets.stream().map(target -> connections.indexOf(target.end())).filter(index -> index >= 0).forEach(feeds::add);
        if (targets.isEmpty()) {
            return ProbeState.NO_RECEIVER;
        }
        Object source = handler(end, cargo);
        return switch (cargo) {
            case ITEMS -> items(end, (IItemHandler) source, targets);
            case ENERGY -> ((IEnergyStorage) source).extractEnergy(end.tier().stats().energy(), true) <= 0 ? ProbeState.EMPTY
                : targets.stream().anyMatch(to -> ((IEnergyStorage) to.handler()).receiveEnergy(end.tier().stats().energy(), true) > 0)
                ? ProbeState.SENDING : ProbeState.FULL;
            case FLUID -> fluid(end, (IFluidHandler) source, targets);
            // Gases are not simulated: a receiver was found
            case CHEMICAL -> ProbeState.SENDING;
        };
    }

    private static ProbeState items(CableEnd end, IItemHandler source, List<CableEnd.Target<Object>> targets) {
        boolean empty = true;
        for (int slot = 0; slot < source.getSlots(); slot++) {
            var offered = source.extractItem(slot, end.tier().stats().items(), true);
            if (offered.isEmpty()) {
                continue;
            }
            empty = false;
            CableFilter.Destination route = end.filter().routeOf(offered);
            for (CableEnd.Target<Object> target : targets) {
                boolean listed = route != null ? target.end().is(route) : end.filter().accepts(offered);
                IItemHandler to = (IItemHandler) target.handler();
                if (listed && target.end().filter().accepts(offered) && target.end().room(to, offered) > 0
                    && ItemHandlerHelper.insertItem(to, offered, true).getCount() < offered.getCount()) {
                    return ProbeState.SENDING;
                }
            }
        }
        return empty ? ProbeState.EMPTY : ProbeState.FULL;
    }

    private static ProbeState fluid(CableEnd end, IFluidHandler source, List<CableEnd.Target<Object>> targets) {
        FluidStack offered = source.drain(end.tier().stats().fluid(), IFluidHandler.FluidAction.SIMULATE);
        if (offered.isEmpty()) {
            return ProbeState.EMPTY;
        }
        return targets.stream().anyMatch(to -> ((IFluidHandler) to.handler()).fill(offered, IFluidHandler.FluidAction.SIMULATE) > 0)
            ? ProbeState.SENDING : ProbeState.FULL;
    }

    private static Object handler(CableEnd end, Cargo cargo) {
        return switch (cargo) {
            case ITEMS -> end.items();
            case ENERGY -> end.energy();
            case FLUID -> end.fluids();
            case CHEMICAL -> MekanismBridge.LOADED ? end.chemicals() : null;
        };
    }
}
