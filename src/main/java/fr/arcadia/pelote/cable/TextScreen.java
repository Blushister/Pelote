package fr.arcadia.pelote.cable;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Optional;

/** The window of the label gun: the name it holds. */
public final class TextScreen extends PopupScreen {
    private final OpenTextPayload asked;

    private TextScreen(OpenTextPayload asked) {
        super(Component.translatable("item.pelote.label_gun"), Component.translatable("pelote.cable.label.name"), 58);
        this.asked = asked;
    }

    static void open(OpenTextPayload asked) {
        Minecraft.getInstance().setScreen(new TextScreen(asked));
    }

    @Override
    protected String firstText() {
        return asked.text();
    }

    @Override
    protected Component emptyText() {
        return Component.translatable("pelote.cable.label.none");
    }

    @Override
    protected void apply(String text) {
        PacketDistributor.sendToServer(new SetTextPayload(Optional.empty(), text));
        onClose();
    }
}
