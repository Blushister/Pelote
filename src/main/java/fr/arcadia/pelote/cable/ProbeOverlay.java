package fr.arcadia.pelote.cable;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

/**
 * The reading of the probe drawn over the world while the probe is in hand: the line through the walls, dots running from
 * the senders to the receivers, a frame per connection, a sign above those that need a look, and a card on the screen.
 */
public final class ProbeOverlay {
    private static final int LINE = 0x4FE3DC;
    private static final double DOT_BLOCKS_PER_TICK = 0.2;
    private static final double DOT_SPACING = 3;
    /** Signs beyond this distance would be an unreadable pile. */
    private static final double SIGNS_WITHIN = 48;

    private static ProbePayload reading;
    private static Level world;
    private static List<List<Vec3>> flows = List.of();

    private ProbeOverlay() {
    }

    static void show(ProbePayload payload) {
        reading = payload;
        world = Minecraft.getInstance().level;
        flows = flows(payload);
    }

    public static boolean isShown() {
        Minecraft minecraft = Minecraft.getInstance();
        return reading != null && minecraft.level == world && minecraft.player != null
            && (reads(minecraft.player.getMainHandItem()) || reads(minecraft.player.getOffhandItem()));
    }

    private static boolean reads(ItemStack stack) {
        return stack.getItem() instanceof NetworkProbeItem || stack.getItem() instanceof LabelGunItem;
    }

    /** The way from each sender to each of its receivers, along the cables that were read. */
    private static List<List<Vec3>> flows(ProbePayload payload) {
        Set<BlockPos> cables = new HashSet<>(payload.cables());
        List<List<Vec3>> flows = new ArrayList<>();
        for (ProbePayload.Connection from : payload.connections()) {
            if (from.state() != ProbeState.SENDING) {
                continue;
            }
            Map<BlockPos, BlockPos> back = new HashMap<>();
            Queue<BlockPos> open = new ArrayDeque<>(List.of(from.pipe()));
            back.put(from.pipe(), from.pipe());
            while (!open.isEmpty()) {
                BlockPos pos = open.poll();
                for (Direction direction : Direction.values()) {
                    BlockPos next = pos.relative(direction);
                    if (cables.contains(next) && back.putIfAbsent(next, pos) == null) {
                        open.add(next);
                    }
                }
            }
            for (int index : from.feeds()) {
                if (index < 0 || index >= payload.connections().size() || !back.containsKey(payload.connections().get(index).pipe())) {
                    continue;
                }
                ProbePayload.Connection to = payload.connections().get(index);
                List<Vec3> way = new ArrayList<>();
                way.add(Vec3.atCenterOf(to.pipe()).relative(to.side(), 0.5));
                for (BlockPos pos = to.pipe(); !pos.equals(from.pipe()); pos = back.get(pos)) {
                    way.add(Vec3.atCenterOf(pos));
                }
                way.add(Vec3.atCenterOf(from.pipe()));
                way.add(Vec3.atCenterOf(from.pipe()).relative(from.side(), 0.5));
                Collections.reverse(way);
                flows.add(way);
            }
        }
        return flows;
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !isShown()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        Vec3 camera = event.getCamera().getPosition();
        // At this stage the camera's rotation is no longer applied for us
        PoseStack pose = new PoseStack();
        pose.mulPose(event.getModelViewMatrix());
        pose.translate(-camera.x, -camera.y, -camera.z);
        drawShapes(pose.last().pose(), minecraft.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false));
        drawSigns(minecraft, pose, camera, event);
    }

    private static void drawShapes(Matrix4f matrix, double now) {
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder lines = Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        Set<BlockPos> cables = new HashSet<>(reading.cables());
        for (BlockPos pos : reading.cables()) {
            Vec3 centre = Vec3.atCenterOf(pos);
            for (Direction direction : Direction.values()) {
                if (direction.getAxisDirection() == Direction.AxisDirection.POSITIVE && cables.contains(pos.relative(direction))) {
                    line(lines, matrix, centre, centre.relative(direction, 1), LINE);
                }
            }
            box(lines, matrix, centre, 0.08, LINE);
        }
        for (ProbePayload.Connection connection : reading.connections()) {
            Vec3 pipe = Vec3.atCenterOf(connection.pipe());
            line(lines, matrix, pipe, pipe.relative(connection.side(), 0.5), connection.state().colour);
            Vec3 machine = Vec3.atCenterOf(connection.pipe().relative(connection.side()));
            // Two frames, a hair apart: one pixel is thin
            box(lines, matrix, machine, 0.52, connection.state().colour);
            box(lines, matrix, machine, 0.535, connection.state().colour);
        }
        draw(lines);
        BufferBuilder dots = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        RenderSystem.disableCull();
        for (List<Vec3> way : flows) {
            double length = way.size() - 2;
            for (double at = now * DOT_BLOCKS_PER_TICK % DOT_SPACING; at < length; at += DOT_SPACING) {
                cube(dots, matrix, along(way, at), 0.09);
            }
        }
        draw(dots);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    private static void draw(BufferBuilder buffer) {
        MeshData mesh = buffer.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    /** The point this many blocks down the way; its first and last steps are half a block. */
    private static Vec3 along(List<Vec3> way, double distance) {
        for (int i = 1; i < way.size(); i++) {
            Vec3 step = way.get(i).subtract(way.get(i - 1));
            double length = step.length();
            if (distance <= length) {
                return way.get(i - 1).add(step.scale(distance / length));
            }
            distance -= length;
        }
        return way.getLast();
    }

    private static void line(BufferBuilder buffer, Matrix4f matrix, Vec3 from, Vec3 to, int colour) {
        buffer.addVertex(matrix, (float) from.x, (float) from.y, (float) from.z).setColor(0xFF000000 | colour);
        buffer.addVertex(matrix, (float) to.x, (float) to.y, (float) to.z).setColor(0xFF000000 | colour);
    }

    private static void box(BufferBuilder buffer, Matrix4f matrix, Vec3 centre, double half, int colour) {
        for (int corner = 0; corner < 8; corner++) {
            for (int axis = 1; axis < 8; axis <<= 1) {
                if ((corner & axis) == 0) {
                    line(buffer, matrix, corner(centre, half, corner), corner(centre, half, corner | axis), colour);
                }
            }
        }
    }

    private static Vec3 corner(Vec3 centre, double half, int bits) {
        return centre.add((bits & 1) == 0 ? -half : half, (bits & 2) == 0 ? -half : half, (bits & 4) == 0 ? -half : half);
    }

    /** A small white cube: the dot that runs along a line. */
    private static void cube(BufferBuilder buffer, Matrix4f matrix, Vec3 centre, double half) {
        int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
        for (int[] face : faces) {
            for (int bits : face) {
                Vec3 at = corner(centre, half, bits);
                buffer.addVertex(matrix, (float) at.x, (float) at.y, (float) at.z).setColor(0xE6FFFFFF);
            }
        }
    }

    /** The name of the connection, what is wrong with it, or both. */
    private static Component sign(ProbePayload.Connection connection) {
        if (!connection.state().isWorthSaying()) {
            return Component.literal(connection.label());
        }
        Component trouble = Component.translatable("pelote.cable.probe." + connection.state().name().toLowerCase(Locale.ROOT));
        return connection.label().isEmpty() ? trouble
            : Component.translatable("pelote.cable.probe.named", connection.label(), trouble);
    }

    private static void drawSigns(Minecraft minecraft, PoseStack pose, Vec3 camera, RenderLevelStageEvent event) {
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        Font font = minecraft.font;
        Map<BlockPos, Integer> stacked = new HashMap<>();
        for (ProbePayload.Connection connection : reading.connections()) {
            BlockPos machine = connection.pipe().relative(connection.side());
            if (!connection.state().isWorthSaying() && connection.label().isEmpty() || camera.distanceTo(Vec3.atCenterOf(machine)) > SIGNS_WITHIN) {
                continue;
            }
            // Several connections of one machine pile their signs up
            int place = stacked.merge(machine, 1, Integer::sum) - 1;
            pose.pushPose();
            pose.translate(machine.getX() + 0.5, machine.getY() + 1.35 + place * 0.3, machine.getZ() + 0.5);
            pose.mulPose(event.getCamera().rotation());
            pose.scale(0.022F, -0.022F, 0.022F);
            Component text = sign(connection);
            float left = -font.width(text) / 2.0F;
            // The plate first and flushed, then the words over it: drawn together, the plate hides some of them
            font.drawInBatch(text, left, 0, 0x01000000, false, pose.last().pose(), buffers, Font.DisplayMode.SEE_THROUGH, 0xD0101417,
                LightTexture.FULL_BRIGHT);
            buffers.endBatch();
            font.drawInBatch(text, left, 0, 0xFF000000 | connection.state().colour, false, pose.last().pose(), buffers,
                Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
            buffers.endBatch();
            pose.popPose();
        }
    }

    /** The card in the top left corner: what the line is made of, and the meaning of the colours. */
    static void renderCard(GuiGraphics graphics, DeltaTracker delta) {
        if (!isShown() || Minecraft.getInstance().options.hideGui) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        long problems = reading.connections().stream().filter(each -> each.state().colour == ProbeState.FULL.colour).count();
        graphics.fill(6, 6, 146, 88, 0xE0161C1F);
        graphics.fill(6, 6, 146, 8, 0xFFF09A2B);
        graphics.drawString(font, Component.translatable("pelote.cable.probe.title"), 12, 13, 0xE6E8E4, false);
        graphics.drawString(font, Component.translatable("pelote.cable.probe.count", reading.cables().size(), reading.connections().size()),
            12, 25, 0xCFD5D4, false);
        graphics.drawString(font, Component.translatable(problems == 0 ? "pelote.cable.probe.fine" : "pelote.cable.probe.problems", problems),
            12, 37, problems == 0 ? ProbeState.SENDING.colour : ProbeState.FULL.colour, false);
        ProbeState[] key = {ProbeState.SENDING, ProbeState.RECEIVING, ProbeState.EMPTY, ProbeState.FULL};
        String[] names = {"key_sends", "key_receives", "key_waits", "key_blocked"};
        for (int i = 0; i < key.length; i++) {
            int x = 12 + i % 2 * 68;
            int y = 53 + i / 2 * 14;
            graphics.fill(x, y, x + 7, y + 7, 0xFF000000 | key[i].colour);
            graphics.drawString(font, Component.translatable("pelote.cable.probe." + names[i]), x + 11, y, 0xCFD5D4, false);
        }
    }
}
