package fr.arcadia.pelote.cable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * One connection of a pipe to a machine: its settings, and the work of a sending one. At each interval it
 * moves one batch, sized by its tier, of each cargo from its machine to the receiving connections of the network. A sender that moves
 * nothing waits twice as long each time, up to {@link #MAX_DELAY_TICKS}.
 */
public final class CableEnd {
    public static final int MAX_DELAY_TICKS = 80;

    private static final int FACES = 6;

    private final CableBlockEntity pipe;
    private final Direction side;
    private final Map<Cargo, CargoSettings> settings = new EnumMap<>(Cargo.class);
    private final CableFilter filter = new CableFilter();
    private final Map<Cargo, BlockCapabilityCache<?, Direction>[]> caches = new EnumMap<>(Cargo.class);
    private CableNetworks.Network lastNetwork;
    private long nextBatchTick;
    private int delayTicks;
    Tier tier = Tier.BASIC;
    /** The receiver served last, per cargo: a round robin goes on from there. */
    private final Map<Cargo, CableEnd> served = new EnumMap<>(Cargo.class);
    /** The name stuck on with the label gun, empty for none. */
    String label = "";

    CableEnd(CableBlockEntity pipe, Direction side) {
        this.pipe = pipe;
        this.side = side;
        for (Cargo cargo : Cargo.values()) {
            settings.put(cargo, new CargoSettings());
        }
        filter.addListener(changed -> wake());
    }

    public CargoSettings settings(Cargo cargo) {
        return settings.get(cargo);
    }

    public CableFilter filter() {
        return filter;
    }

    public Direction side() {
        return side;
    }

    public BlockPos pipePos() {
        return pipe.getBlockPos();
    }

    CableBlockEntity pipe() {
        return pipe;
    }

    public String label() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
        pipe.setChanged();
    }

    public Tier tier() {
        return tier;
    }

    public void setTier(Tier tier) {
        this.tier = tier;
        wake();
        pipe.tiersChanged();
    }

    /** Whether a filter entry sending to {@code destination} means this connection. */
    boolean is(CableFilter.Destination destination) {
        return destination.pipe().equals(pipePos()) && destination.side() == side
            && destination.dimension() == pipe.getLevel().dimension();
    }

    CableFilter.Destination destination() {
        return new CableFilter.Destination(pipe.getLevel().dimension(), pipePos(), side);
    }

    public void setMode(Cargo cargo, PortMode mode) {
        settings(cargo).mode = mode;
        wake();
        show();
    }

    public void setChannel(Cargo cargo, int channel) {
        settings(cargo).channel = Math.clamp(channel, 0, CargoSettings.CHANNELS - 1);
        wake();
    }

    public void addPriority(Cargo cargo, int step) {
        CargoSettings of = settings(cargo);
        of.priority = Math.clamp(of.priority + step, -CargoSettings.MAX_PRIORITY, CargoSettings.MAX_PRIORITY);
        wake();
    }

    public void nextShare(Cargo cargo) {
        CargoSettings of = settings(cargo);
        of.share = Share.values()[(of.share.ordinal() + 1) % Share.values().length];
        wake();
    }

    public void addKeep(Cargo cargo, int step) {
        CargoSettings of = settings(cargo);
        of.keep = Math.clamp(of.keep + step, 0, CargoSettings.KEEP_STEPS.length - 1);
        wake();
    }

    public void nextRedstone(Cargo cargo) {
        CargoSettings of = settings(cargo);
        of.redstone = RedstoneRule.values()[(of.redstone.ordinal() + 1) % RedstoneRule.values().length];
        wake();
    }

    public void setAim(Cargo cargo, @Nullable Direction face) {
        settings(cargo).aim = face;
        wake();
    }

    public void setWhitelist(boolean whitelist) {
        filter.whitelist = whitelist;
        wake();
    }

    public void setMatch(int slot, CableFilter.Match match) {
        filter.rule(slot).match = match;
        wake();
    }

    public void nextTag(int slot) {
        int tags = CableFilter.tagsOf(filter.getItem(slot)).size();
        filter.rule(slot).tag = tags == 0 ? 0 : (filter.rule(slot).tag + 1) % tags;
        wake();
    }

    public void toggleDamage(int slot) {
        filter.rule(slot).ignoreDamage = !filter.rule(slot).ignoreDamage;
        wake();
    }

    public void toggleComponents(int slot) {
        filter.rule(slot).ignoreComponents = !filter.rule(slot).ignoreComponents;
        wake();
    }

    public void setDestination(int slot, @Nullable CableFilter.Destination destination) {
        filter.rule(slot).destination = destination;
        wake();
    }

    /** Each click on "send to" takes the next receiving connection, the closest first, then none again. */
    void nextDestination(int slot) {
        List<CableFilter.Destination> receivers = new ArrayList<>();
        List<Peer> peers = others(CableNetworks.of(pipe.getLevel(), pipe.getBlockPos()));
        // Those of this side of the relays first
        peers.sort(Comparator.<Peer, Boolean>comparing(peer -> peer.via() != null)
            .thenComparingDouble(peer -> peer.end().pipePos().distSqr(pipe.getBlockPos())));
        for (Peer peer : peers) {
            if (peer.end().settings(Cargo.ITEMS).mode == PortMode.INSERT) {
                receivers.add(peer.end().destination());
            }
        }
        CableFilter.Destination current = filter.rule(slot).destination;
        int next = current == null ? 0 : receivers.indexOf(current) + 1;
        setDestination(slot, next < receivers.size() ? receivers.get(next) : null);
    }

    private void wake() {
        delayTicks = 0;
        nextBatchTick = 0;
        pipe.setChanged();
    }

    private boolean sends() {
        for (CargoSettings of : settings.values()) {
            if (of.mode == PortMode.EXTRACT) {
                return true;
            }
        }
        return false;
    }

    /** The collar of the pipe tells whether it takes from its machine. */
    private void show() {
        Level level = pipe.getLevel();
        if (level != null && !level.isClientSide && pipe.connects(side)) {
            BlockState state = pipe.getBlockState();
            level.setBlock(pipe.getBlockPos(), state.setValue(CableBlock.side(side), sends() ? CableSide.PULL : CableSide.MACHINE),
                Block.UPDATE_CLIENTS);
        }
    }

    void tick() {
        if (!sends()) {
            return;
        }
        Level level = pipe.getLevel();
        CableNetworks.Network network = CableNetworks.of(level, pipe.getBlockPos());
        if (network != lastNetwork) {
            lastNetwork = network;
            delayTicks = 0;
            nextBatchTick = 0;
        }
        long now = level.getGameTime();
        if (now < nextBatchTick) {
            return;
        }
        boolean moved = sendBatch(network);
        int interval = PeloteConfig.INTERVAL.get();
        delayTicks = moved ? interval : Math.clamp(delayTicks * 2L, interval, Math.max(interval, MAX_DELAY_TICKS));
        nextBatchTick = now + delayTicks;
    }

    /** A connection this one can reach: {@code via} is null without a relay in between. */
    record Peer(CableEnd end, @Nullable CableNetworks.Reach via) {
    }

    List<Peer> others(CableNetworks.Network network) {
        List<Peer> others = new ArrayList<>();
        collect(network, null, others);
        for (CableNetworks.Reach reach : CableNetworks.reaches(network)) {
            collect(reach.network(), reach, others);
        }
        return others;
    }

    private void collect(CableNetworks.Network network, @Nullable CableNetworks.Reach via, List<Peer> into) {
        for (BlockPos pos : network.ends()) {
            if (network.level().getBlockEntity(pos) instanceof CableBlockEntity other) {
                for (Direction direction : Direction.values()) {
                    // Two connections to the same machine would only move its content in circles
                    if (other.connects(direction)
                        && !(network.level() == pipe.getLevel() && pos.relative(direction).equals(machinePos()))) {
                        into.add(new Peer(other.end(direction), via));
                    }
                }
            }
        }
    }

    boolean powered() {
        return pipe.getLevel().hasNeighborSignal(pipe.getBlockPos());
    }

    /**
     * A receiving connection and its handler.
     *
     * @param route    the pipes from this sender to the receiver, or to the relay that leads to it
     * @param distance the length of the whole way
     */
    record Target<H>(CableEnd end, H handler, List<BlockPos> route, int distance) {
        /** The face a capsule drawn along the route goes into: the receiver's, or the relay's. */
        Direction entry() {
            if (distance == route.size()) {
                return end.side;
            }
            BlockPos step = route.getLast().subtract(route.get(route.size() - 2));
            return Direction.fromDelta(step.getX(), step.getY(), step.getZ());
        }
    }

    <H> List<Target<H>> targets(Cargo cargo, CableNetworks.Network network, List<Peer> others, Function<CableEnd, H> handlerOf) {
        CargoSettings mine = settings(cargo);
        List<Target<H>> targets = new ArrayList<>();
        for (Peer peer : others) {
            CableEnd other = peer.end();
            CargoSettings theirs = other.settings(cargo);
            if (theirs.mode != PortMode.INSERT || theirs.channel != mine.channel || !theirs.redstone.allows(other.powered())) {
                continue;
            }
            H handler = handlerOf.apply(other);
            if (handler != null) {
                CableNetworks.Reach via = peer.via();
                List<BlockPos> route = network.route(pipe.getBlockPos(), via == null ? other.pipePos() : via.exit());
                int distance = route.size()
                    + (via == null ? 0 : via.behind() + via.network().route(via.entry(), other.pipePos()).size());
                targets.add(new Target<>(other, handler, route, distance));
            }
        }
        switch (mine.share) {
            case NEAREST -> targets.sort(Comparator.comparingInt(Target::distance));
            case FARTHEST -> targets.sort(Comparator.comparingInt((Target<H> target) -> target.distance()).reversed());
            case ROUND_ROBIN -> startAfter(targets, served.get(cargo));
            case RANDOM -> {
                for (int i = targets.size() - 1; i > 0; i--) {
                    Collections.swap(targets, i, pipe.getLevel().random.nextInt(i + 1));
                }
            }
        }
        // Stable: the share order above stands among equal priorities
        targets.sort(Comparator.comparingInt((Target<H> target) -> target.end().settings(cargo).priority).reversed());
        return targets;
    }

    /**
     * Puts first the receiver that follows the last one served. Not a count of batches: the receivers that refuse the
     * cargo would give their turns to whoever comes after them.
     */
    private static <H> void startAfter(List<Target<H>> targets, @Nullable CableEnd last) {
        for (int i = 0; i < targets.size(); i++) {
            if (targets.get(i).end() == last) {
                Collections.rotate(targets, -(i + 1));
                return;
            }
        }
    }

    private boolean sendBatch(CableNetworks.Network network) {
        List<Peer> others = others(network);
        boolean powered = powered();
        boolean moved = false;
        for (Cargo cargo : Cargo.values()) {
            CargoSettings of = settings(cargo);
            if (of.mode != PortMode.EXTRACT || !of.redstone.allows(powered)) {
                continue;
            }
            moved |= switch (cargo) {
                case ITEMS -> sendItems(network, others);
                case ENERGY -> send(cargo, network, others, CableEnd::energy, Transfer::energy);
                case FLUID -> send(cargo, network, others, CableEnd::fluids, Transfer::fluid);
                case CHEMICAL -> MekanismBridge.LOADED && send(cargo, network, others, CableEnd::chemicals, MekanismBridge::move);
            };
        }
        return moved;
    }

    private interface Mover<H> {
        int move(H source, H receiver, int budget);
    }

    private <H> boolean send(Cargo cargo, CableNetworks.Network network, List<Peer> others, Function<CableEnd, H> handlerOf, Mover<H> mover) {
        H source = handlerOf.apply(this);
        if (source == null) {
            return false;
        }
        int batch = tier.stats().batch(cargo);
        int budget = batch;
        List<BlockPos> shown = null;
        Direction entry = null;
        for (Target<H> target : targets(cargo, network, others, handlerOf)) {
            if (budget <= 0) {
                break;
            }
            int moved = mover.move(source, target.handler(), budget);
            if (moved > 0) {
                budget -= moved;
                served.put(cargo, target.end());
                if (shown == null) {
                    shown = target.route();
                    entry = target.entry();
                }
            }
        }
        launch(cargo, shown, entry);
        return budget < batch;
    }

    private boolean sendItems(CableNetworks.Network network, List<Peer> others) {
        IItemHandler source = items();
        if (source == null) {
            return false;
        }
        List<Target<IItemHandler>> targets = targets(Cargo.ITEMS, network, others, CableEnd::items);
        int batch = tier.stats().items();
        int budget = batch;
        List<BlockPos> shown = null;
        Direction entry = null;
        for (int slot = 0; slot < source.getSlots() && budget > 0 && !targets.isEmpty(); slot++) {
            for (Target<IItemHandler> target : targets) {
                ItemStack offered = source.extractItem(slot, budget, true);
                if (offered.isEmpty()) {
                    break;
                }
                CableFilter.Destination route = filter.routeOf(offered);
                if (route != null) {
                    if (!target.end().is(route)) {
                        continue;
                    }
                } else if (!filter.accepts(offered)) {
                    break;
                }
                if (!target.end().filter.accepts(offered)) {
                    continue;
                }
                int room = target.end().room(target.handler(), offered);
                if (room <= 0) {
                    continue;
                }
                offered.setCount(Math.min(offered.getCount(), room));
                int accepted = offered.getCount() - ItemHandlerHelper.insertItem(target.handler(), offered, true).getCount();
                if (accepted > 0) {
                    ItemStack taken = source.extractItem(slot, accepted, false);
                    ItemStack refused = ItemHandlerHelper.insertItem(target.handler(), taken, false);
                    budget -= taken.getCount() - refused.getCount();
                    giveBack(source, refused);
                    served.put(Cargo.ITEMS, target.end());
                    if (shown == null) {
                        shown = target.route();
                        entry = target.entry();
                    }
                }
            }
        }
        launch(Cargo.ITEMS, shown, entry);
        return budget < batch;
    }

    /** How many more of this item the receiver wants. Counting its machine is only paid when a limit is set. */
    int room(IItemHandler machine, ItemStack stack) {
        int keep = settings(Cargo.ITEMS).keepAmount();
        if (keep == 0) {
            return Integer.MAX_VALUE;
        }
        for (int slot = 0; slot < machine.getSlots() && keep > 0; slot++) {
            ItemStack held = machine.getStackInSlot(slot);
            if (ItemStack.isSameItem(held, stack)) {
                keep -= held.getCount();
            }
        }
        return keep;
    }

    /** A receiver may refuse what it accepted in simulation: the rest returns to the source, or drops, never vanishes. */
    private void giveBack(IItemHandler source, ItemStack refused) {
        if (!refused.isEmpty()) {
            ItemStack left = ItemHandlerHelper.insertItem(source, refused, false);
            if (!left.isEmpty()) {
                Block.popResource(pipe.getLevel(), pipe.getBlockPos(), left);
            }
        }
    }

    /** Shows the players around one capsule for the batch. It is a picture: the cargo has already arrived. */
    private void launch(Cargo cargo, @Nullable List<BlockPos> route, @Nullable Direction entry) {
        if (route != null && route.size() <= CapsulePayload.MAX_PIPES) {
            PacketDistributor.sendToPlayersTrackingChunk((ServerLevel) pipe.getLevel(), new ChunkPos(pipe.getBlockPos()),
                new CapsulePayload(cargo, route, side, entry));
        }
    }

    BlockPos machinePos() {
        return pipe.getBlockPos().relative(side);
    }

    IItemHandler items() {
        return handler(Cargo.ITEMS, Capabilities.ItemHandler.BLOCK);
    }

    IEnergyStorage energy() {
        return handler(Cargo.ENERGY, Capabilities.EnergyStorage.BLOCK);
    }

    IFluidHandler fluids() {
        return handler(Cargo.FLUID, Capabilities.FluidHandler.BLOCK);
    }

    Object chemicals() {
        return handler(Cargo.CHEMICAL, MekanismBridge.capability());
    }

    /**
     * The machine's handler on the face the cable touches. When that face offers none, or one without a single slot or
     * tank, those of the other faces: top first to put in, bottom first to take out, as hoppers and furnaces expect. So a
     * cable works by any face, even one the machine keeps closed: to stop it, the connection is set to off. A face aimed
     * by the player is used as it is.
     */
    @SuppressWarnings("unchecked")
    private <T> T handler(Cargo cargo, BlockCapability<T, Direction> capability) {
        if (!pipe.getLevel().isLoaded(machinePos())) {
            return null;
        }
        BlockCapabilityCache<?, Direction>[] ofCargo = caches.computeIfAbsent(cargo, key -> (BlockCapabilityCache<?, Direction>[]) new BlockCapabilityCache<?, ?>[FACES + 1]);
        Direction aim = settings(cargo).aim;
        if (aim != null) {
            return (T) cached(ofCargo, capability, aim);
        }
        T found = (T) cached(ofCargo, capability, side.getOpposite());
        Direction first = settings(cargo).mode == PortMode.EXTRACT ? Direction.DOWN : Direction.UP;
        if (!holds(found)) {
            found = (T) cached(ofCargo, capability, first);
        }
        for (int i = 0; !holds(found) && i < FACES; i++) {
            found = (T) cached(ofCargo, capability, Direction.values()[i]);
        }
        // Last: a handler without a face is often there to be looked at, and refuses everything
        if (!holds(found)) {
            found = (T) cached(ofCargo, capability, null);
        }
        return found;
    }

    /** A composter answers on its sides with an inventory of no slot: that is no way in. */
    private static boolean holds(@Nullable Object handler) {
        if (handler instanceof IItemHandler items) {
            return items.getSlots() > 0;
        }
        if (handler instanceof IFluidHandler fluids) {
            return fluids.getTanks() > 0;
        }
        return handler != null;
    }

    @SuppressWarnings("unchecked")
    private <T> T cached(BlockCapabilityCache<?, Direction>[] ofCargo, BlockCapability<T, Direction> capability, @Nullable Direction face) {
        int index = face == null ? FACES : face.ordinal();
        if (ofCargo[index] == null) {
            ofCargo[index] = BlockCapabilityCache.create(capability, (ServerLevel) pipe.getLevel(), machinePos(), face);
        }
        return (T) ofCargo[index].getCapability();
    }

    CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        settings.forEach((cargo, of) -> tag.put(cargo.key(), of.save()));
        tag.put("filter", filter.save(registries));
        return tag;
    }

    void load(CompoundTag tag, HolderLookup.Provider registries) {
        settings.forEach((cargo, of) -> of.load(tag.getCompound(cargo.key())));
        filter.load(tag.getCompound("filter"), registries);
    }

    /** Puts another connection's saved settings on this one. */
    void paste(CompoundTag tag, HolderLookup.Provider registries) {
        load(tag, registries);
        wake();
        show();
    }
}
