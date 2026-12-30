package fr.arcadia.pelote.cable;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.arcadia.pelote.Pelote;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The window of the connections of a pipe: the kind of cargo on the left, the face at the top, what decides who is served
 * on the right, and for items the filter, whose slots open their own window on a right click. Every change goes to the
 * server as a menu button; what is drawn comes back from it.
 */
public final class CableScreen extends AbstractContainerScreen<CableMenu> {
    private static final int LIGHT = 0xE6E8E4;
    private static final int LABEL = 0xCFD5D4;
    private static final int INK = 0x1B2125;
    private static final int INK_SHADE = 0xF4F5F2;
    private static final int PRESSED_INK = 0x1B2125;
    private static final int PRESSED_SHADE = 0xFFC25C;
    private static final int AMBER = 0xFFAA28;
    private static final int SHADE = 0x161C1F;
    /** Cells of the unfolded cube, in the order of {@link Direction#values()}. */
    private static final int[][] NET = {{1, 2}, {1, 0}, {1, 1}, {3, 1}, {0, 1}, {2, 1}};

    private record Zone(int x, int y, int width, int height, Runnable action) {
        boolean holds(double atX, double atY) {
            return atX >= x && atX < x + width && atY >= y && atY < y + height;
        }
    }

    /** What can be clicked in the frame being drawn; the window of a filter slot replaces it all. */
    private final List<Zone> zones = new ArrayList<>();
    private Cargo tab = Cargo.ITEMS;
    private int openSlot = -1;

    public CableScreen(CableMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 236;
        imageHeight = 226;
    }

    @Override
    protected void init() {
        super.init();
        // The tabs hang on the left and the panel on the right: the whole is what gets centred
        leftPos = (width - 326) / 2 + 28;
        topPos = (height - imageHeight) / 2 + 4;
    }

    private void press(int action, int argument) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, CableMenu.button(action, argument));
    }

    private static void sprite(GuiGraphics graphics, String name, int x, int y, int width, int height) {
        RenderSystem.enableBlend();
        graphics.blitSprite(ResourceLocation.fromNamespaceAndPath(Pelote.MOD_ID, "cable/" + name), x, y, width, height);
    }

    private void write(GuiGraphics graphics, Component text, int x, int y, int colour, int shade) {
        graphics.drawString(font, text, x + 1, y + 1, shade, false);
        graphics.drawString(font, text, x, y, colour, false);
    }

    private void centred(GuiGraphics graphics, Component text, int x, int width, int y, int colour, int shade) {
        write(graphics, text, x + (width - font.width(text)) / 2, y, colour, shade);
    }

    private static Component word(String key, Object... arguments) {
        return Component.translatable("pelote.cable." + key, arguments);
    }

    private static Component word(Enum<?> value, String group) {
        return word(group + "." + value.name().toLowerCase(Locale.ROOT));
    }

    /** A key with its label; a pressed one is amber and sits one pixel lower. */
    private void key(GuiGraphics graphics, String sprite, int x, int y, int width, int height, Component label, boolean pressed,
                     Runnable action) {
        sprite(graphics, pressed ? sprite + "_on" : sprite, x, y, width, height);
        centred(graphics, label, x, width, y + (height - 8) / 2 + (pressed ? 1 : 0), pressed ? PRESSED_INK : INK,
            pressed ? PRESSED_SHADE : INK_SHADE);
        zones.add(new Zone(x, y, width, height, action));
    }

    private void counter(GuiGraphics graphics, int x, int y, String value, int action) {
        key(graphics, "step", x + 7, y, 11, 15, Component.literal("-"), false, () -> press(action, tab.ordinal() * 2));
        sprite(graphics, "drum", x + 19, y, 28, 15);
        centred(graphics, Component.literal(value), x + 19, 28, y + 4, AMBER, SHADE);
        key(graphics, "step", x + 48, y, 11, 15, Component.literal("+"), false, () -> press(action, tab.ordinal() * 2 + 1));
    }

    private ItemStack machine(Direction side) {
        BlockState state = minecraft.level.getBlockState(menu.pos().relative(side));
        return new ItemStack(state.getBlock());
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        zones.clear();
        int x = leftPos;
        int y = topPos;
        boolean items = tab == Cargo.ITEMS;
        menu.showFilter(items);
        for (Cargo cargo : Cargo.values()) {
            // Gases only exist with Mekanism; the last tab, so hiding it moves nothing
            if (cargo == Cargo.CHEMICAL && !MekanismBridge.LOADED) {
                continue;
            }
            boolean on = cargo == tab;
            int tabX = x + (on ? -28 : -25);
            int tabY = y + 22 + cargo.ordinal() * 30;
            sprite(graphics, on ? "tab_on" : "tab", tabX, tabY, on ? 32 : 29, 28);
            sprite(graphics, "capsule_" + cargo.key(), tabX + 6, tabY + 9, 16, 10);
            zones.add(new Zone(tabX, tabY, on ? 28 : 25, 28, () -> tab = cargo));
        }
        sprite(graphics, "window", x, y, imageWidth, imageHeight);
        renderFaces(graphics, x, y);
        renderAim(graphics, x, y);
        renderPorthole(graphics, x, y);
        sprite(graphics, "title", x + 58, y - 8, 120, 17);
        Component title = menu.label().isEmpty() ? word("title", word("side." + menu.face().getName()))
            : Component.literal(font.plainSubstrByWidth(menu.label(), 112));
        centred(graphics, title, x, imageWidth, y - 4, INK, INK_SHADE);
        PortMode mode = menu.mode(tab);
        PortMode[] modes = {PortMode.INSERT, PortMode.EXTRACT, PortMode.OFF};
        String[] icons = {"↓ ", "↑ ", "✕ "};
        for (int i = 0; i < modes.length; i++) {
            PortMode each = modes[i];
            key(graphics, "key", x + 12 + i * 71, y + 84, 70, 18, Component.literal(icons[i]).append(each.label()), mode == each,
                () -> press(CableMenu.MODE, tab.ordinal() * 3 + each.ordinal()));
        }
        if (items) {
            write(graphics, word("filter"), x + 12, y + 106, LABEL, SHADE);
            sprite(graphics, "slots", x + 12, y + 116, 162, 18);
            boolean whitelist = menu.isWhitelist();
            key(graphics, "list", x + 176, y + 116, 48, 18, word(whitelist ? "whitelist" : "blacklist"), whitelist,
                () -> press(CableMenu.WHITELIST, 0));
        } else {
            centred(graphics, word("no_filter"), x, imageWidth, y + 117, 0x8A8F99, SHADE);
        }
        renderPanel(graphics, x + 232, y + 6);
    }

    private void renderFaces(GuiGraphics graphics, int x, int y) {
        write(graphics, word("face"), x + 12, y + 15, LABEL, SHADE);
        BlockState state = minecraft.level.getBlockState(menu.pos());
        for (Direction side : Direction.values()) {
            int cellX = x + 12 + NET[side.ordinal()][0] * 17;
            int cellY = y + 26 + NET[side.ordinal()][1] * 17;
            boolean linked = state.getBlock() instanceof CableBlock && state.getValue(CableBlock.side(side)).isMachine();
            sprite(graphics, linked ? "cell_linked" : "cell", cellX, cellY, 18, 18);
            if (linked) {
                graphics.renderItem(machine(side), cellX + 1, cellY + 1);
                zones.add(new Zone(cellX, cellY, 17, 17, () -> press(CableMenu.FACE, side.ordinal())));
            } else {
                Component letter = word("letter." + side.getName());
                graphics.drawString(font, letter, cellX + 9 - font.width(letter) / 2, cellY + 5, 0x6C737B, false);
            }
            if (side == menu.face()) {
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                graphics.renderOutline(cellX, cellY, 18, 18, 0xFFF09A2B);
                graphics.pose().popPose();
            }
        }
    }

    /** Which face of the machine the cable uses, beside the net of the cable's own faces. */
    private void renderAim(GuiGraphics graphics, int x, int y) {
        centred(graphics, word("aim"), x + 47, 35, y + 31, LABEL, SHADE);
        Direction aim = menu.aim(tab);
        key(graphics, "choice", x + 47, y + 61, 35, 16, word("aim." + (aim == null ? "auto" : aim.getName())), aim != null,
            () -> press(CableMenu.AIM, tab.ordinal()));
    }

    private void renderPorthole(GuiGraphics graphics, int x, int y) {
        sprite(graphics, "porthole", x + 88, y + 14, 136, 66);
        PortMode mode = menu.mode(tab);
        if (mode != PortMode.OFF) {
            // Runs away from the machine plate on the left when sending, towards it when receiving
            float phase = (System.currentTimeMillis() % 2400) / 2400.0F;
            int travel = Math.round((mode == PortMode.EXTRACT ? phase : 1 - phase) * 54);
            sprite(graphics, "pod_" + tab.key(), x + 114 + travel, y + 30, 46, 20);
        }
        Component name = machine(menu.face()).getHoverName();
        // A line of its own: beside the rate, a long name ran into it
        String shown = font.plainSubstrByWidth(name.getString(), 112);
        write(graphics, Component.literal(shown), x + 100, y + 22, INK, INK_SHADE);
        Tier tier = menu.tier();
        key(graphics, "wide", x + 92, y + 52, 64, 13,
            tier == Tier.BASIC ? tier.label() : Component.literal("✕ ").append(tier.label()), false,
            () -> press(CableMenu.REMOVE_UPGRADE, 0));
        Component rate = word("rate", Amounts.of(tab, tier.stats().batch(tab)), seconds(PeloteConfig.INTERVAL.get()));
        write(graphics, rate, x + 212 - font.width(rate), y + 66, INK, INK_SHADE);
    }

    private static String seconds(int ticks) {
        return ticks % 20 == 0 ? Integer.toString(ticks / 20) : Double.toString(ticks / 20.0);
    }

    private void renderPanel(GuiGraphics graphics, int x, int y) {
        sprite(graphics, "panel", x, y, 66, 204);
        centred(graphics, word("channel"), x, 66, y + 8, LABEL, SHADE);
        for (int channel = 0; channel < CargoSettings.CHANNELS; channel++) {
            int gemX = x + 10 + (channel % 3) * 16 + (channel > 2 ? 8 : 0);
            int gemY = y + 18 + (channel / 3) * 15;
            sprite(graphics, "gem_" + channel, gemX, gemY, 14, 14);
            if (menu.channel(tab) == channel) {
                graphics.renderOutline(gemX, gemY, 14, 14, 0xFFF09A2B);
            }
            int chosen = channel;
            zones.add(new Zone(gemX, gemY, 14, 14, () -> press(CableMenu.CHANNEL, tab.ordinal() * CargoSettings.CHANNELS + chosen)));
        }
        centred(graphics, word("priority"), x, 66, y + 52, LABEL, SHADE);
        int priority = menu.priority(tab);
        counter(graphics, x, y + 62, priority > 0 ? "+" + priority : Integer.toString(priority), CableMenu.PRIORITY);
        centred(graphics, word("share"), x, 66, y + 84, LABEL, SHADE);
        key(graphics, "wide", x + 7, y + 94, 52, 16, word(menu.share(tab), "share"), false, () -> press(CableMenu.SHARE, tab.ordinal()));
        if (tab == Cargo.ITEMS) {
            centred(graphics, word("keep"), x, 66, y + 118, LABEL, SHADE);
            int keep = menu.keepAmount(tab);
            counter(graphics, x, y + 128, keep == 0 ? "∞" : Integer.toString(keep), CableMenu.KEEP);
        }
        centred(graphics, word("redstone"), x, 66, y + 152, LABEL, SHADE);
        RedstoneRule redstone = menu.redstone(tab);
        sprite(graphics, "cell_linked", x + 23, y + 163, 20, 20);
        graphics.renderItem(new ItemStack(switch (redstone) {
            case IGNORED -> Items.GUNPOWDER;
            case WHEN_POWERED -> Items.REDSTONE_TORCH;
            case WHEN_UNPOWERED -> Items.LEVER;
        }), x + 25, y + 165);
        zones.add(new Zone(x + 23, y + 163, 20, 20, () -> press(CableMenu.REDSTONE, tab.ordinal())));
        centred(graphics, word(redstone, "redstone_rule"), x, 66, y + 187, LABEL, SHADE);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // The plate and the panels carry their own names
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // The window of a slot covers the slots: they must not answer the mouse under it
        super.render(graphics, openSlot < 0 ? mouseX : -1, openSlot < 0 ? mouseY : -1, partialTick);
        if (tab == Cargo.ITEMS) {
            renderMarks(graphics);
        }
        if (openSlot >= 0 && (tab != Cargo.ITEMS || menu.getSlot(openSlot).getItem().isEmpty())) {
            openSlot = -1;
        }
        if (openSlot >= 0) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 400);
            renderRule(graphics, openSlot);
            graphics.pose().popPose();
        } else {
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    private void renderMarks(GuiGraphics graphics) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 250);
        for (int slot = 0; slot < CableFilter.SLOTS; slot++) {
            if (menu.getSlot(slot).getItem().isEmpty()) {
                continue;
            }
            int x = leftPos + 12 + slot * 18;
            int y = topPos + 116;
            if (menu.match(slot) != CableFilter.Match.ITEM) {
                graphics.fill(x + 10, y + 8, x + 17, y + 17, 0xFF1A0E0C);
                boolean tag = menu.match(slot) == CableFilter.Match.TAG;
                graphics.drawString(font, tag ? "T" : "M", x + 11, y + 9, tag ? 0xFFDC70 : 0x8EE860, false);
            }
            if (menu.destination(slot) != null) {
                for (int i = 0; i < 4; i++) {
                    graphics.vLine(x + 2 + i, y + 1 + i, y + 9 - i, 0xFFF09A2B);
                }
            }
        }
        graphics.pose().popPose();
    }

    private void lever(GuiGraphics graphics, int x, int y, Component label, boolean on, Runnable action) {
        sprite(graphics, on ? "lever_on" : "lever", x + 12, y, 24, 11);
        write(graphics, label, x + 42, y + 2, LIGHT, SHADE);
        zones.add(new Zone(x + 12, y, 160, 11, action));
    }

    private void renderRule(GuiGraphics graphics, int slot) {
        zones.clear();
        int x = leftPos + 28;
        int y = topPos + 26;
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0x99080A0C);
        sprite(graphics, "popup", x, y, 180, 182);
        sprite(graphics, "plate", x + 58, y - 8, 64, 17);
        centred(graphics, word("slot", slot + 1), x, 180, y - 4, INK, INK_SHADE);
        zones.add(new Zone(x + 165, y + 4, 11, 11, () -> openSlot = -1));
        write(graphics, Component.literal("✕"), x + 167, y + 6, LIGHT, SHADE);

        ItemStack stack = menu.getSlot(slot).getItem();
        sprite(graphics, "cell", x + 12, y + 14, 18, 18);
        graphics.renderItem(stack, x + 13, y + 15);
        write(graphics, Component.literal(font.plainSubstrByWidth(stack.getHoverName().getString(), 120)), x + 35, y + 19, LIGHT, SHADE);

        write(graphics, word("criterion"), x + 12, y + 38, LABEL, SHADE);
        CableFilter.Match match = menu.match(slot);
        for (CableFilter.Match each : CableFilter.Match.values()) {
            key(graphics, "choice", x + 12 + each.ordinal() * 52, y + 48, 51, 16, word(each, "match"), match == each,
                () -> press(CableMenu.MATCH, slot * 3 + each.ordinal()));
        }
        sprite(graphics, "field", x + 12, y + 66, 155, 14);
        String value = switch (match) {
            case ITEM -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            case MOD -> "@" + BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
            case TAG -> {
                List<TagKey<Item>> tags = CableFilter.tagsOf(stack);
                yield tags.isEmpty() ? word("no_tag").getString() : "#" + tags.get(Math.floorMod(menu.tag(slot), tags.size())).location();
            }
        };
        write(graphics, Component.literal(font.plainSubstrByWidth(value, 148)), x + 16, y + 69, AMBER, SHADE);
        if (match == CableFilter.Match.TAG) {
            zones.add(new Zone(x + 12, y + 66, 155, 14, () -> press(CableMenu.TAG, slot)));
        }

        if (match == CableFilter.Match.ITEM) {
            lever(graphics, x, y + 85, word("ignore_damage"), menu.ignoresDamage(slot), () -> press(CableMenu.DAMAGE, slot));
            lever(graphics, x, y + 99, word("ignore_components"), menu.ignoresComponents(slot), () -> press(CableMenu.COMPONENTS, slot));
        }

        // Only a sending connection chooses where its items go
        if (menu.mode(Cargo.ITEMS) == PortMode.EXTRACT) {
            renderDestination(graphics, slot, x, y);
        }
        key(graphics, "half", x + 12, y + 153, 76, 18, word("copy"), false, () -> press(CableMenu.COPY, 0));
        key(graphics, "half", x + 91, y + 153, 76, 18, word("paste"), false, () -> press(CableMenu.PASTE, 0));
    }

    private void renderDestination(GuiGraphics graphics, int slot, int x, int y) {
        write(graphics, word("send_to"), x + 12, y + 115, LABEL, SHADE);
        sprite(graphics, "cell", x + 12, y + 125, 18, 18);
        MenuInfoPayload.Destination to = menu.destination(slot);
        if (to == null) {
            write(graphics, word("anywhere"), x + 35, y + 130, LIGHT, SHADE);
        } else {
            graphics.renderItem(new ItemStack(to.machine()), x + 13, y + 126);
            // The name given with the label gun, or else that of the block
            String name = to.label().isEmpty() ? to.machine().getName().getString() : to.label();
            write(graphics, Component.literal(font.plainSubstrByWidth(name, 108)), x + 35, y + 126, LIGHT, SHADE);
            write(graphics, to.away() < 0 ? word("other_dimension") : word("away", to.away()), x + 35, y + 136, 0x8A8F99, SHADE);
            key(graphics, "clear", x + 148, y + 125, 19, 18, Component.literal("✕"), false, () -> press(CableMenu.CLEAR_DESTINATION, slot));
        }
        zones.add(new Zone(x + 12, y + 125, 134, 18, () -> press(CableMenu.DESTINATION, slot)));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (openSlot < 0 && button == 1 && tab == Cargo.ITEMS && menu.getCarried().isEmpty()) {
            for (int slot = 0; slot < CableFilter.SLOTS; slot++) {
                if (isHovering(menu.getSlot(slot).x, menu.getSlot(slot).y, 16, 16, mouseX, mouseY) && !menu.getSlot(slot).getItem().isEmpty()) {
                    openSlot = slot;
                    return true;
                }
            }
        }
        for (Zone zone : zones) {
            if (zone.holds(mouseX, mouseY)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                zone.action().run();
                return true;
            }
        }
        return openSlot >= 0 || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return openSlot >= 0 || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Escape or the inventory key closes the window of a slot before the whole screen
        if (openSlot >= 0) {
            if (keyCode == 256 || minecraft.options.keyInventory.matches(keyCode, scanCode)) {
                openSlot = -1;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int button) {
        return mouseX < guiLeft - 28 || mouseX >= guiLeft + 298 || mouseY < guiTop - 8 || mouseY >= guiTop + imageHeight;
    }

    public void openRule(int slot) {
        openSlot = slot;
    }

    public void showTab(Cargo cargo) {
        tab = cargo;
    }
}
