package fr.arcadia.pelote.cable;

import fr.arcadia.pelote.Pelote;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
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
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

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
    public static final Supplier<BlockEntityType<CableBlockEntity>> PIPE_ENTITY = BLOCK_ENTITIES.register("cable",
        () -> BlockEntityType.Builder.of(CableBlockEntity::new, PIPE.get()).build(null));
    public static final Supplier<MenuType<CableMenu>> MENU = MENUS.register("cable",
        () -> IMenuTypeExtension.create((id, inventory, buffer) -> new CableMenu(id, inventory, buffer.readBlockPos())));

    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Pelote.MOD_ID);

    static {
        TABS.register("main", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.pelote"))
            .icon(() -> new ItemStack(PIPE_ITEM.get())).displayItems((parameters, output) -> {
                output.accept(PIPE_ITEM.get());
                output.accept(PROBE.get());
                output.accept(STAMP.get());
            }).build());
    }

    private PeloteContent() {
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
        modEventBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1")
            .playToClient(CapsulePayload.TYPE, CapsulePayload.CODEC, (payload, context) -> CapsuleRenderer.launch(payload))
            .playToClient(ProbePayload.TYPE, ProbePayload.CODEC, (payload, context) -> ProbeOverlay.show(payload)));
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> CableNetworks.forgetChunk(event.getLevel(), event.getChunk().getPos()));
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload event) -> CableNetworks.forgetChunk(event.getLevel(), event.getChunk().getPos()));
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> CableNetworks.forgetLevel(event.getLevel()));
    }
}
