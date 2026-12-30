package fr.arcadia.pelote.cable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Optional;

/** The window of a relay: its frequency, and the relays it reaches. */
public final class RelayScreen extends PopupScreen {
    private RelayPayload relay;

    private RelayScreen(RelayPayload relay) {
        super(Component.translatable("block.pelote.relay"), Component.translatable("pelote.cable.relay.frequency"), 182);
        this.relay = relay;
    }

    static void show(RelayPayload relay) {
        Screen open = Minecraft.getInstance().screen;
        if (open instanceof RelayScreen screen && screen.relay.pos().equals(relay.pos())) {
            screen.relay = relay;
        } else if (relay.opening()) {
            Minecraft.getInstance().setScreen(new RelayScreen(relay));
        }
    }

    /** For the self test. */
    public int linked() {
        return relay.linked();
    }

    @Override
    protected String firstText() {
        return relay.frequency();
    }

    @Override
    protected Component emptyText() {
        return Component.translatable("pelote.cable.relay.default");
    }

    @Override
    protected void apply(String text) {
        PacketDistributor.sendToServer(new SetTextPayload(Optional.of(relay.pos()), text));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        int linked = relay.linked();
        graphics.drawString(font, linked == 0 ? Component.translatable("pelote.cable.relay.alone")
            : Component.translatable("pelote.cable.relay.linked", linked), left + 12, top + 54,
            linked == 0 ? ProbeState.EMPTY.colour : ProbeState.SENDING.colour);
        Component tier = relay.tier().label();
        graphics.drawString(font, tier, left + 170 - font.width(tier), top + 54, FAINT);
        ItemStack icon = new ItemStack(PeloteContent.RELAY_ITEM.get());
        int y = top + 66;
        for (GlobalPos partner : relay.partners()) {
            sprite(graphics, "cell", left + 12, y, 18, 18);
            graphics.renderItem(icon, left + 13, y + 1);
            graphics.drawString(font, dimension(partner), left + 35, y + 1, LIGHT);
            graphics.drawString(font, partner.pos().getX() + ", " + partner.pos().getY() + ", " + partner.pos().getZ(),
                left + 35, y + 10, FAINT);
            y += 20;
        }
        if (linked > relay.partners().size()) {
            graphics.drawString(font, Component.translatable("pelote.cable.relay.more", linked - relay.partners().size()),
                left + 35, y, FAINT);
        }
    }

    /** The name of the three vanilla dimensions, the id of any other. */
    private static Component dimension(GlobalPos at) {
        ResourceLocation id = at.dimension().location();
        return Component.translatableWithFallback("pelote.cable.dimension." + id.getPath(), id.toString());
    }
}
