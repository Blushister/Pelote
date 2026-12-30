package fr.arcadia.pelote.cable;

import fr.arcadia.pelote.Pelote;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

@EventBusSubscriber(modid = Pelote.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {
    }

    @SubscribeEvent
    public static void screens(RegisterMenuScreensEvent event) {
        event.register(PeloteContent.MENU.get(), CableScreen::new);
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent stage) -> CapsuleRenderer.render(stage));
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent stage) -> ProbeOverlay.render(stage));
    }

    @SubscribeEvent
    public static void layers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Pelote.MOD_ID, "probe"), ProbeOverlay::renderCard);
    }

    @SubscribeEvent
    public static void colors(RegisterColorHandlersEvent.Block event) {
        event.register(new CableTint(), PeloteContent.PIPE.get());
    }

    @SubscribeEvent
    public static void models(ModelEvent.RegisterAdditional event) {
        CapsuleRenderer.registerModels(event);
    }
}
