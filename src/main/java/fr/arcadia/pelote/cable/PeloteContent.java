package fr.arcadia.pelote.cable;

import fr.arcadia.pelote.Pelote;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

/** Registration of the cable, its block entity (only where it touches a machine) and the window of a connection. */
public final class PeloteContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Pelote.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Pelote.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Pelote.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Pelote.MOD_ID);

    public static final DeferredBlock<CableBlock> PIPE = BLOCKS.register("cable", () -> new CableBlock(metal()));
    public static final DeferredItem<BlockItem> PIPE_ITEM = ITEMS.registerSimpleBlockItem("cable", PIPE);
    public static final DeferredItem<NetworkProbeItem> PROBE = ITEMS.registerItem("network_probe", NetworkProbeItem::new,
        new Item.Properties().stacksTo(1));
    public static final DeferredItem<SettingsStampItem> STAMP = ITEMS.registerItem("settings_stamp", SettingsStampItem::new,
        new Item.Properties().stacksTo(1));
    public static final DeferredItem<LabelGunItem> LABEL_GUN = ITEMS.registerItem("label_gun", LabelGunItem::new,
        new Item.Properties().stacksTo(1));
    public static final DeferredBlock<RelayBlock> RELAY = BLOCKS.register("relay", () -> new RelayBlock(metal()));
    public static final DeferredItem<BlockItem> RELAY_ITEM = ITEMS.registerSimpleBlockItem("relay", RELAY);
    public static final Supplier<BlockEntityType<RelayBlockEntity>> RELAY_ENTITY = BLOCK_ENTITIES.register("relay",
        () -> BlockEntityType.Builder.of(RelayBlockEntity::new, RELAY.get()).build(null));
    public static final Supplier<BlockEntityType<CableBlockEntity>> PIPE_ENTITY = BLOCK_ENTITIES.register("cable",
        () -> BlockEntityType.Builder.of(CableBlockEntity::new, PIPE.get()).build(null));
    public static final Supplier<MenuType<CableMenu>> MENU = MENUS.register("cable",
        () -> IMenuTypeExtension.create((id, inventory, buffer) -> new CableMenu(id, inventory, buffer.readBlockPos())));

    public static final Map<Tier, DeferredItem<UpgradeItem>> UPGRADES = upgrades();

    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Pelote.MOD_ID);

    static {
        TABS.register("main", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.pelote"))
            .icon(() -> new ItemStack(PIPE_ITEM.get())).displayItems((parameters, output) -> {
                output.accept(PIPE_ITEM.get());
                output.accept(RELAY_ITEM.get());
                output.accept(PROBE.get());
                output.accept(STAMP.get());
                output.accept(LABEL_GUN.get());
                UPGRADES.values().forEach(upgrade -> output.accept(upgrade.get()));
            }).build());
    }

    private PeloteContent() {
    }

    private static Map<Tier, DeferredItem<UpgradeItem>> upgrades() {
        Map<Tier, DeferredItem<UpgradeItem>> upgrades = new EnumMap<>(Tier.class);
        for (Tier tier : Tier.values()) {
            if (tier != Tier.BASIC) {
                upgrades.put(tier, ITEMS.registerItem(tier.key() + "_upgrade", properties -> new UpgradeItem(tier, properties)));
            }
        }
        return upgrades;
    }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0F).noOcclusion();
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        MENUS.register(modEventBus);
        TABS.register(modEventBus);
        modEventBus.addListener((RegisterDataMapTypesEvent event) -> event.register(TierStats.TYPE));
        modEventBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1")
            .playToClient(CapsulePayload.TYPE, CapsulePayload.CODEC, (payload, context) -> CapsuleRenderer.launch(payload))
            .playToClient(ProbePayload.TYPE, ProbePayload.CODEC, (payload, context) -> ProbeOverlay.show(payload))
            .playToClient(OpenTextPayload.TYPE, OpenTextPayload.CODEC, (payload, context) -> TextScreen.open(payload))
            .playToClient(RelayPayload.TYPE, RelayPayload.CODEC, (payload, context) -> RelayScreen.show(payload))
            .playToClient(MenuInfoPayload.TYPE, MenuInfoPayload.CODEC, (payload, context) -> {
                if (context.player().containerMenu instanceof CableMenu menu && menu.containerId == payload.containerId()) {
                    menu.receive(payload);
                }
            })
            .playToServer(SetTextPayload.TYPE, SetTextPayload.CODEC,
                (payload, context) -> TextEntry.accept((ServerPlayer) context.player(), payload)));
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> CableNetworks.forgetChunk(event.getLevel(), event.getChunk().getPos()));
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload event) -> CableNetworks.forgetChunk(event.getLevel(), event.getChunk().getPos()));
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> CableNetworks.forgetLevel(event.getLevel()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> RelayBlockEntity.forgetAll());
    }
}
