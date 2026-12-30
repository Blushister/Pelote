package fr.arcadia.pelote.cable;

import com.mojang.authlib.properties.PropertyMap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.arcadia.pelote.Pelote;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Draws the capsules the server announced: a picture running along the line, holding nothing. Drawn before the glass of
 * the tubes, which is translucent.
 */
public final class CapsuleRenderer {
    private static final double BLOCKS_PER_TICK = 0.3;
    /** Beyond this many in flight the new ones are not drawn: a factory must not cost frames. */
    private static final int MOST = 200;

    /** Two capsules closer than this would draw into each other: only the older one shows. */
    private static final double ROOM = 1.5;

    /** One capsule in this many is the head of vyrriox instead. */
    private static final int HEAD_ODDS = 100_000;

    private record Capsule(Cargo cargo, List<Vec3> points, double start, boolean isHead) {
    }

    private static final List<Capsule> FLYING = new ArrayList<>();
    /** Where this frame has drawn a capsule, by block. */
    private static final Map<BlockPos, Vec3> DRAWN = new HashMap<>();
    private static net.minecraft.world.level.Level world;
    private static ItemStack head;
    private static boolean headNext;

    private CapsuleRenderer() {
    }

    private static ModelResourceLocation model(Cargo cargo) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(Pelote.MOD_ID, "block/cable/capsule_" + cargo.key()));
    }

    static void registerModels(ModelEvent.RegisterAdditional event) {
        for (Cargo cargo : Cargo.values()) {
            event.register(model(cargo));
        }
    }

    public static int flying() {
        return FLYING.size();
    }

    /** For the self test, which cannot wait for the draw. */
    public static void showHeadNext() {
        headNext = true;
    }

    /** Made at the first capsule, long before the draw picks it, so that the skin has arrived by then. */
    private static ItemStack head() {
        if (head == null) {
            ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
            new ResolvableProfile(Optional.of("vyrriox"), Optional.empty(), new PropertyMap()).resolve()
                .thenAcceptAsync(profile -> stack.set(DataComponents.PROFILE, profile), Minecraft.getInstance());
            head = stack;
        }
        return head;
    }

    static void launch(CapsulePayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || FLYING.size() >= MOST || payload.route().isEmpty()) {
            return;
        }
        List<BlockPos> route = payload.route();
        List<Vec3> points = new ArrayList<>(route.size() + 2);
        points.add(Vec3.atCenterOf(route.getFirst()).relative(payload.from(), 0.45));
        route.forEach(pos -> points.add(Vec3.atCenterOf(pos)));
        points.add(Vec3.atCenterOf(route.getLast()).relative(payload.to(), 0.45));
        head();
        boolean isHead = headNext || minecraft.level.random.nextInt(HEAD_ODDS) == 0;
        headNext = false;
        FLYING.add(new Capsule(payload.cargo(), points, minecraft.level.getGameTime(), isHead));
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != world) {
            world = minecraft.level;
            FLYING.clear();
            HeadTrail.clear();
        }
        if (world != null) {
            HeadTrail.fade(world.getGameTime());
        }
        if (FLYING.isEmpty()) {
            return;
        }
        double now = world.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        DRAWN.clear();
        FLYING.removeIf(capsule -> !draw(minecraft, capsule, (now - capsule.start()) * BLOCKS_PER_TICK, camera, pose, buffers));
        // All of them: the head draws with the types of its skin
        buffers.endBatch();
    }

    /** False once the capsule has reached its end. */
    private static boolean draw(Minecraft minecraft, Capsule capsule, double travelled, Vec3 camera, PoseStack pose,
                                MultiBufferSource buffers) {
        List<Vec3> points = capsule.points();
        for (int i = 1; i < points.size(); i++) {
            Vec3 from = points.get(i - 1);
            Vec3 step = points.get(i).subtract(from);
            double length = step.length();
            if (travelled > length) {
                travelled -= length;
                continue;
            }
            Vec3 at = from.add(step.scale(Math.max(0, travelled) / length));
            Direction way = Direction.getNearest(step.x, step.y, step.z);
            BlockPos pos = BlockPos.containing(at);
            if (capsule.isHead()) {
                HeadTrail.stain(pos, minecraft.level.getGameTime());
                drawHead(minecraft, way.getAxis(), at, camera, LevelRenderer.getLightColor(minecraft.level, pos), pose, buffers);
                return true;
            }
            if (crowded(pos, way, at)) {
                return true;
            }
            DRAWN.put(pos, at);
            BakedModel baked = minecraft.getModelManager().getModel(model(capsule.cargo()));
            // Only the gas is see-through
            RenderType type = capsule.cargo() == Cargo.CHEMICAL ? RenderType.translucent() : RenderType.solid();
            pose.pushPose();
            pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            // The model lies along X, around the middle of a block
            if (way.getAxis() == Direction.Axis.Z) {
                pose.mulPose(Axis.YP.rotationDegrees(90));
            } else if (way.getAxis() == Direction.Axis.Y) {
                pose.mulPose(Axis.ZP.rotationDegrees(90));
            }
            pose.translate(-0.5, -0.5, -0.5);
            minecraft.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(type), null, baked, 1, 1, 1,
                LevelRenderer.getLightColor(minecraft.level, pos), OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
            pose.popPose();
            return true;
        }
        return false;
    }

    private static boolean crowded(BlockPos pos, Direction way, Vec3 at) {
        for (BlockPos near : new BlockPos[] {pos, pos.relative(way), pos.relative(way.getOpposite())}) {
            Vec3 other = DRAWN.get(near);
            if (other != null && other.distanceToSqr(at) < ROOM * ROOM) {
                return true;
            }
        }
        return false;
    }

    /**
     * The head slides along the line, upright and square to it, on the player's side. A little wider than the tube, so
     * that the rails do not cross the face.
     */
    private static void drawHead(Minecraft minecraft, Direction.Axis way, Vec3 at, Vec3 camera, int light, PoseStack pose,
                                 MultiBufferSource buffers) {
        double x = way == Direction.Axis.X ? 0 : camera.x - at.x;
        double z = way == Direction.Axis.Z ? 0 : camera.z - at.z;
        float quarter = Mth.HALF_PI * Math.round((float) Mth.atan2(x, z) / Mth.HALF_PI);
        pose.pushPose();
        pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
        pose.mulPose(Axis.YP.rotation(quarter));
        pose.scale(0.7F, 0.7F, 0.7F);
        // A skull sits on the floor of its block
        pose.translate(0, 0.25, 0);
        minecraft.getItemRenderer().renderStatic(head(), ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers,
            minecraft.level, 0);
        pose.popPose();
    }
}
