package fr.arcadia.pelote.cable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The window of the connections of one pipe, one face at a time. The filter slots are ghosts: they remember a copy of one
 * item and never take or give a real one. A button is {@code action * 100 + argument}; the server checks both.
 */
public final class CableMenu extends AbstractContainerMenu {
    public static final int FACE = 0;
    public static final int MODE = 1;
    public static final int CHANNEL = 2;
    public static final int PRIORITY = 3;
    public static final int SHARE = 4;
    public static final int KEEP = 5;
    public static final int REDSTONE = 6;
    public static final int WHITELIST = 7;
    public static final int MATCH = 8;
    public static final int TAG = 9;
    public static final int DAMAGE = 10;
    public static final int COMPONENTS = 11;
    public static final int DESTINATION = 12;
    public static final int CLEAR_DESTINATION = 13;
    public static final int COPY = 14;
    public static final int PASTE = 15;
    public static final int AIM = 16;
    public static final int REMOVE_UPGRADE = 17;

    private static final String CLIPBOARD = "pelote:pipe_settings";
    private static final int CARGO_DATA = 2;
    private static final int PER_CARGO = 7;
    private static final int SLOT_DATA = CARGO_DATA + PER_CARGO * 4;
    private static final int PER_SLOT = 2;
    private static final int TIER_DATA = SLOT_DATA + PER_SLOT * CableFilter.SLOTS;
    private static final int DATA_COUNT = TIER_DATA + 1;

    private final BlockPos pos;
    @Nullable
    private final CableBlockEntity pipe;
    private Direction face;
    private final ContainerData data;
    private final Player viewer;
    @Nullable
    private MenuInfoPayload info;
    /** Client side: the filter slots only show on the items tab. */
    private boolean filterShown = true;

    public static int button(int action, int argument) {
        return action * 100 + argument;
    }

    /** Client side: the content arrives through the slots and the data slots. */
    CableMenu(int id, Inventory inventory, BlockPos pos) {
        this(id, inventory, pos, null, Direction.DOWN);
    }

    public CableMenu(int id, Inventory inventory, CableBlockEntity pipe, Direction face) {
        this(id, inventory, pipe.getBlockPos(), pipe, face);
    }

    private CableMenu(int id, Inventory inventory, BlockPos pos, @Nullable CableBlockEntity pipe, Direction face) {
        super(PeloteContent.MENU.get(), id);
        this.pos = pos;
        this.pipe = pipe;
        this.face = face;
        viewer = inventory.player;
        data = pipe == null ? new SimpleContainerData(DATA_COUNT) : serverData();
        Container ghosts = new Ghosts();
        for (int column = 0; column < CableFilter.SLOTS; column++) {
            addSlot(new Slot(ghosts, column, 13 + column * 18, 117) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }

                @Override
                public boolean mayPickup(Player player) {
                    return false;
                }

                @Override
                public boolean isActive() {
                    return filterShown;
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 38 + column * 18, 144 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 38 + column * 18, 202));
        }
        addDataSlots(data);
    }

    /** The filter of the face being looked at. */
    private final class Ghosts implements Container {
        private final CableFilter client = pipe == null ? new CableFilter() : null;

        private Container filter() {
            return pipe == null ? client : end().filter();
        }

        @Override
        public int getContainerSize() {
            return CableFilter.SLOTS;
        }

        @Override
        public boolean isEmpty() {
            return filter().isEmpty();
        }

        @Override
        public ItemStack getItem(int slot) {
            return filter().getItem(slot);
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            filter().setItem(slot, stack);
        }

        @Override
        public void setChanged() {
            filter().setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            filter().clearContent();
        }
    }

    private CableEnd end() {
        return pipe.end(face);
    }

    private ContainerData serverData() {
        return new SimpleContainerData(DATA_COUNT) {
            @Override
            public int get(int index) {
                if (index == 0) {
                    return face.ordinal();
                }
                if (index == 1) {
                    return end().filter().isWhitelist() ? 1 : 0;
                }
                if (index == TIER_DATA) {
                    return end().tier().ordinal();
                }
                if (index < SLOT_DATA) {
                    CargoSettings of = end().settings(Cargo.values()[(index - CARGO_DATA) / PER_CARGO]);
                    return switch ((index - CARGO_DATA) % PER_CARGO) {
                        case 0 -> of.mode().ordinal();
                        case 1 -> of.channel();
                        case 2 -> of.priority();
                        case 3 -> of.share().ordinal();
                        case 4 -> of.keep;
                        case 5 -> of.redstone().ordinal();
                        // 0 is automatic
                        default -> of.aim() == null ? 0 : of.aim().ordinal() + 1;
                    };
                }
                CableFilter.Rule rule = end().filter().rule((index - SLOT_DATA) / PER_SLOT);
                return (index - SLOT_DATA) % PER_SLOT == 0
                    ? rule.match().ordinal() | (rule.ignoresDamage() ? 4 : 0) | (rule.ignoresComponents() ? 8 : 0)
                    : rule.tag();
            }
        };
    }

    /** Sent apart from the data slots: names, and machines the client may not see. */
    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (pipe != null && viewer instanceof ServerPlayer player) {
            MenuInfoPayload now = readInfo();
            if (!now.equals(info)) {
                info = now;
                PacketDistributor.sendToPlayer(player, now);
            }
        }
    }

    private MenuInfoPayload readInfo() {
        List<Optional<MenuInfoPayload.Destination>> destinations = new ArrayList<>(CableFilter.SLOTS);
        for (int slot = 0; slot < CableFilter.SLOTS; slot++) {
            destinations.add(Optional.ofNullable(end().filter().rule(slot).destination()).map(this::describe));
        }
        return new MenuInfoPayload(containerId, end().label(), destinations);
    }

    private MenuInfoPayload.Destination describe(CableFilter.Destination to) {
        ServerLevel level = ((ServerLevel) pipe.getLevel()).getServer().getLevel(to.dimension());
        BlockPos machine = to.pipe().relative(to.side());
        boolean loaded = level != null && level.isLoaded(machine) && level.isLoaded(to.pipe());
        String label = loaded && level.getBlockEntity(to.pipe()) instanceof CableBlockEntity other && other.connects(to.side())
            ? other.end(to.side()).label() : "";
        return new MenuInfoPayload.Destination(loaded ? level.getBlockState(machine).getBlock() : Blocks.AIR, label,
            level == pipe.getLevel() ? to.pipe().distManhattan(pos) : -1);
    }

    /** Client side. */
    void receive(MenuInfoPayload received) {
        info = received;
    }

    public String label() {
        return info == null ? "" : info.label();
    }

    @Nullable
    public MenuInfoPayload.Destination destination(int slot) {
        return info == null ? null : info.destinations().get(slot).orElse(null);
    }

    public BlockPos pos() {
        return pos;
    }

    public Direction face() {
        return Direction.values()[data.get(0)];
    }

    public Tier tier() {
        return Tier.values()[data.get(TIER_DATA)];
    }

    public boolean isWhitelist() {
        return data.get(1) != 0;
    }

    private int cargo(Cargo cargo, int field) {
        return data.get(CARGO_DATA + cargo.ordinal() * PER_CARGO + field);
    }

    public PortMode mode(Cargo cargo) {
        return PortMode.values()[cargo(cargo, 0)];
    }

    public int channel(Cargo cargo) {
        return cargo(cargo, 1);
    }

    public int priority(Cargo cargo) {
        return cargo(cargo, 2);
    }

    public Share share(Cargo cargo) {
        return Share.values()[cargo(cargo, 3)];
    }

    public int keepAmount(Cargo cargo) {
        return CargoSettings.KEEP_STEPS[cargo(cargo, 4)];
    }

    public RedstoneRule redstone(Cargo cargo) {
        return RedstoneRule.values()[cargo(cargo, 5)];
    }

    @Nullable
    public Direction aim(Cargo cargo) {
        int face = cargo(cargo, 6);
        return face == 0 ? null : Direction.values()[face - 1];
    }

    private int rule(int slot, int field) {
        return data.get(SLOT_DATA + slot * PER_SLOT + field);
    }

    public CableFilter.Match match(int slot) {
        return CableFilter.Match.values()[rule(slot, 0) & 3];
    }

    public boolean ignoresDamage(int slot) {
        return (rule(slot, 0) & 4) != 0;
    }

    public boolean ignoresComponents(int slot) {
        return (rule(slot, 0) & 8) != 0;
    }

    public int tag(int slot) {
        return rule(slot, 1);
    }

    public void showFilter(boolean shown) {
        filterShown = shown;
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId >= 0 && slotId < CableFilter.SLOTS) {
            if (clickType == ClickType.PICKUP) {
                ItemStack carried = getCarried();
                slots.get(slotId).set(carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(1));
            }
            return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    /** Shift click from the inventory lists the item without moving it. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index >= CableFilter.SLOTS) {
            ItemStack stack = slots.get(index).getItem();
            for (int slot = 0; slot < CableFilter.SLOTS; slot++) {
                ItemStack listed = slots.get(slot).getItem();
                if (ItemStack.isSameItem(listed, stack)) {
                    break;
                }
                if (listed.isEmpty()) {
                    slots.get(slot).set(stack.copyWithCount(1));
                    break;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (pipe == null || id < 0) {
            return false;
        }
        int argument = id % 100;
        Cargo[] cargos = Cargo.values();
        CableEnd end = end();
        switch (id / 100) {
            case FACE -> {
                if (argument >= 6 || !pipe.connects(Direction.values()[argument])) {
                    return false;
                }
                face = Direction.values()[argument];
            }
            case MODE -> {
                if (argument >= cargos.length * 3) {
                    return false;
                }
                end.setMode(cargos[argument / 3], PortMode.values()[argument % 3]);
            }
            case CHANNEL -> {
                if (argument >= cargos.length * CargoSettings.CHANNELS) {
                    return false;
                }
                end.setChannel(cargos[argument / CargoSettings.CHANNELS], argument % CargoSettings.CHANNELS);
            }
            case PRIORITY, KEEP -> {
                if (argument >= cargos.length * 2) {
                    return false;
                }
                int step = argument % 2 == 0 ? -1 : 1;
                if (id / 100 == PRIORITY) {
                    end.addPriority(cargos[argument / 2], step);
                } else {
                    end.addKeep(cargos[argument / 2], step);
                }
            }
            case SHARE, REDSTONE -> {
                if (argument >= cargos.length) {
                    return false;
                }
                if (id / 100 == SHARE) {
                    end.nextShare(cargos[argument]);
                } else {
                    end.nextRedstone(cargos[argument]);
                }
            }
            case AIM -> {
                if (argument >= cargos.length) {
                    return false;
                }
                // Automatic, then the six faces
                Direction now = end.settings(cargos[argument]).aim();
                int next = (now == null ? 0 : now.ordinal() + 1) + 1;
                end.setAim(cargos[argument], next > 6 ? null : Direction.values()[next - 1]);
            }
            case REMOVE_UPGRADE -> {
                if (!player.mayBuild()) {
                    return false;
                }
                UpgradeItem.give(player, end.tier());
                end.setTier(Tier.BASIC);
            }
            case WHITELIST -> end.setWhitelist(!end.filter().isWhitelist());
            case MATCH -> {
                if (argument >= CableFilter.SLOTS * 3) {
                    return false;
                }
                end.setMatch(argument / 3, CableFilter.Match.values()[argument % 3]);
            }
            case TAG, DAMAGE, COMPONENTS, DESTINATION, CLEAR_DESTINATION -> {
                if (argument >= CableFilter.SLOTS || end.filter().getItem(argument).isEmpty()) {
                    return false;
                }
                switch (id / 100) {
                    case TAG -> end.nextTag(argument);
                    case DAMAGE -> end.toggleDamage(argument);
                    case COMPONENTS -> end.toggleComponents(argument);
                    case DESTINATION -> end.nextDestination(argument);
                    default -> end.setDestination(argument, null);
                }
            }
            // Kept on the player, so nothing outlives them
            case COPY -> player.getPersistentData().put(CLIPBOARD, end.save(player.registryAccess()));
            case PASTE -> {
                CompoundTag copied = player.getPersistentData().getCompound(CLIPBOARD);
                if (copied.isEmpty()) {
                    return false;
                }
                end.paste(copied, player.registryAccess());
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        if (pipe == null) {
            return true;
        }
        return !pipe.isRemoved() && pipe.connects(face)
            && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64;
    }
}
