package dev.orbitvisual.cosmetic;

import com.mojang.math.Axis;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.module.Cosmetics.Piece;
import dev.orbitvisual.module.Cosmetics.Slot;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.EnumMap;

final class CompanionPet {
    private static final RenderStateDataKey<Frame> PET = RenderStateDataKey.create(() -> "Orbit companion");
    private static final CompanionPet INSTANCE = new CompanionPet();
    private final EnumMap<Piece, CosmeticsRenderer.Accessory> models = new EnumMap<>(Piece.class);
    private ClientLevel level;
    private Vec3 previous, feet;
    private float oldYaw, yaw, oldWalk, walk, oldSit, sit;

    static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(INSTANCE::tick);
        LevelExtractionEvents.END_EXTRACTION.register(INSTANCE::extract);
        LevelRenderEvents.COLLECT_SUBMITS.register(INSTANCE::submit);
    }

    private void tick(Minecraft client) {
        var owner = client.player;
        if (owner == null || client.level == null || OrbitVisual.cosmetics().equipped(Slot.COMPANION) == null
                || owner.isInvisible() || owner.isSpectator()) {
            feet = null;
            level = null;
            return;
        }

        double angle = Math.toRadians(owner.yBodyRot);
        double sin = Math.sin(angle), cos = Math.cos(angle);
        // Walk slightly ahead and to the player's side so the companion is visible when looking down.
        Vec3 target = owner.position().add(-cos * 0.96 - sin * 1.10, 0, -sin * 0.96 + cos * 1.10);
        var obstruction = client.level.clip(new ClipContext(owner.position().add(0, 0.45, 0), target.add(0, 0.45, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
        if (obstruction.getType() == HitResult.Type.BLOCK) {
            Vec3 boundary = owner.position().lerp(obstruction.getLocation(), 0.68);
            target = new Vec3(boundary.x, target.y, boundary.z);
        }
        boolean warp = feet == null || level != client.level || target.distanceToSqr(feet) > 36;
        Vec3 next = warp ? target : feet.lerp(target, 0.25);
        Vec3 ray = new Vec3(next.x, target.y + 1.25, next.z);
        var ground = client.level.clip(new ClipContext(ray, ray.add(0, -3.75, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
        double floor = ground.getType() == HitResult.Type.BLOCK ? ground.getLocation().y : target.y;
        if (ground.getType() == HitResult.Type.MISS && owner.onGround()) {
            // The preferred side may overhang a cliff; stay on the owner's supported block.
            next = owner.position();
            floor = next.y;
        }
        next = new Vec3(next.x, warp || floor >= feet.y ? floor : Mth.lerp(0.55, feet.y, floor), next.z);
        if (warp) {
            level = client.level;
            feet = previous = next;
            yaw = oldYaw = owner.yBodyRot;
            sit = oldSit = walk = oldWalk = 0;
            return;
        }
        previous = feet;
        feet = next;
        oldYaw = yaw;
        oldWalk = walk;
        oldSit = sit;
        Vec3 step = feet.subtract(previous);
        float speed = (float) step.horizontalDistance();
        walk = Mth.lerp(0.45f, walk, Mth.clamp(speed * 5, 0, 1));
        sit = Mth.lerp(0.12f, sit, walk < 0.08f ? 1 : 0);
        Vec3 facing = speed > 0.035 ? step : owner.position().subtract(feet);
        float heading = (float) Math.toDegrees(Math.atan2(-facing.x, facing.z));
        yaw = Mth.approachDegrees(yaw, heading, 15);
    }

    private void extract(LevelExtractionContext context) {
        Frame frame = null;
        Piece piece = OrbitVisual.cosmetics().equipped(Slot.COMPANION);
        if (feet != null && level == context.level() && piece != null) {
            float delta = context.levelState().worldPartialTicks;
            Vec3 pos = previous.lerp(feet, delta);
            var light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(pos.x, pos.y + 0.30, pos.z));
            float time = (context.levelState().gameTime % 120000) + delta;
            frame = new Frame(piece, pos, Mth.rotLerp(delta, oldYaw, yaw), light,
                    new CosmeticsRenderer.Animation(time, Mth.lerp(delta, oldWalk, walk), Mth.lerp(delta, oldSit, sit)));
        }
        context.levelState().setData(PET, frame);
    }

    private void submit(LevelRenderContext context) {
        Frame frame = context.levelState().getData(PET);
        if (frame == null) return;
        var pose = context.poseStack();
        pose.pushPose();
        pose.translate(frame.position.subtract(context.levelState().cameraRenderState.pos));
        pose.rotateDegrees(Axis.YP, 180 - frame.yaw);
        pose.scale(-1, -1, 1);
        models.computeIfAbsent(frame.piece, CosmeticsRenderer.Accessory::new).draw(context.submitNodeCollector(), pose, frame.light, frame.motion);
        pose.popPose();
    }

    private record Frame(Piece piece, Vec3 position, float yaw, int light, CosmeticsRenderer.Animation motion) {}
}
