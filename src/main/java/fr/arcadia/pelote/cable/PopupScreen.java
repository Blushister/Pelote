package fr.arcadia.pelote.cable;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.arcadia.pelote.Pelote;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;

/** A small window drawn like the one of a cable: a title, one field to write and its key. */
abstract class PopupScreen extends Screen {
    protected static final int WIDTH = 180;
    protected static final int LIGHT = 0xE6E8E4;
    protected static final int LABEL = 0xCFD5D4;
    protected static final int FAINT = 0x8A8F99;
    private static final int INK = 0x1B2125;

    private final int windowHeight;
    private final Component fieldName;
    private EditBox box;
    protected int left;
    protected int top;

    protected PopupScreen(Component title, Component fieldName, int windowHeight) {
        super(title);
        this.fieldName = fieldName;
        this.windowHeight = windowHeight;
    }

    /** What the field holds when the window opens. */
    protected abstract String firstText();

    /** What the empty field means. */
    protected abstract Component emptyText();

    protected abstract void apply(String text);

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - windowHeight) / 2 + 4;
        String typed = box == null ? firstText() : box.getValue();
        box = new EditBox(font, left + 16, top + 33, 96, 10, fieldName);
        box.setBordered(false);
        box.setMaxLength(TextEntry.MAX_LENGTH);
        box.setValue(typed);
        addRenderableWidget(box);
        setInitialFocus(box);
    }

    private void validate() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        apply(box.getValue());
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Enter or the key of the number pad
        if (keyCode == 257 || keyCode == 335) {
            validate();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (mouseX >= left + 118 && mouseX < left + 170 && mouseY >= top + 29 && mouseY < top + 45) {
            validate();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    protected static void sprite(GuiGraphics graphics, String name, int x, int y, int width, int height) {
        RenderSystem.enableBlend();
        graphics.blitSprite(ResourceLocation.fromNamespaceAndPath(Pelote.MOD_ID, "cable/" + name), x, y, width, height);
    }

    private void centred(GuiGraphics graphics, Component text, int x, int across, int y) {
        graphics.drawString(font, text, x + (across - font.width(text)) / 2, y, INK, false);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(graphics);
        sprite(graphics, "popup", left, top, WIDTH, windowHeight);
        int plate = font.width(title) + 16;
        sprite(graphics, "plate", left + (WIDTH - plate) / 2, top - 8, plate, 17);
        centred(graphics, title, left, WIDTH, top - 4);
        graphics.drawString(font, fieldName, left + 12, top + 17, LABEL);
        graphics.fill(left + 12, top + 29, left + 114, top + 45, 0xFF161C1F);
        // Not the hint of the box: it hides while the box has the focus
        if (box.getValue().isEmpty()) {
            graphics.drawString(font, emptyText(), left + 22, top + 33, FAINT);
        }
        sprite(graphics, "wide", left + 118, top + 29, 52, 16);
        centred(graphics, Component.translatable("pelote.cable.relay.apply"), left + 118, 52, top + 33);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
