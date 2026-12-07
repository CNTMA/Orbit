package com.orbitdlc.client.module.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class KillGhost {
    private static EntityModelSet cachedModels;
    private static GhostModel wideModel, slimModel;
    private final LivingEntity victim;
    private final KillEffect.Style style;
    private final long start;
    private final float duration, size, intensity;
    private final int color;
    private final boolean trails;
    private final PlayerSkin skin;
    private final LivingEntityRenderState mobModel;
    private final float halfHeight;
    private final Vec3 from, center;
    private final float yaw, turn;
    private Vec3 position, velocity;
    private float simulated, landing = -1f;
    private float pitch, roll;

    KillGhost(LivingEntity victim, KillEffect.Style style, long start, float duration, float size,
              float intensity, float force, boolean trails, int color, Vec3 impulse) {
        this.victim = victim;
        this.style = style;
        this.start = start;
        this.duration = duration;
        this.size = size;
        this.intensity = intensity;
        this.trails = trails;
        this.color = color;
        skin = victim instanceof AbstractClientPlayer player ? player.getSkin() : null;
        halfHeight = skin != null ? .92f : Math.max(.18f, victim.getBbHeight() * .51f);
        var dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        if (skin == null && dispatcher.getRenderer(victim).createRenderState(victim, 1f) instanceof LivingEntityRenderState state) {
            state.deathTime = 0f;
            state.nameTag = null;
            state.shadowPieces.clear();
            ((KillCorpseState) state).orbitdlc$setKillCorpse(false);
            mobModel = state;
        } else {
            mobModel = null;
        }
        yaw = victim.yBodyRot;
        turn = (id() & 1) == 0 ? 1f : -1f;
        from = victim.position().add(0, halfHeight, 0);
        center = style == KillEffect.Style.BLACK_HOLE ? from.add(impulse.scale(.95 * size)).add(0, .65 * size, 0) : from;
        position = from;
        velocity = impulse.scale(2.7 * force).add(0, 2.25 * force, 0);
    }

    int id() { return victim.getId(); }
    boolean isModelFor(net.minecraft.world.entity.Entity entity) { return victim == entity; }
    KillEffect.Style style() { return style; }
    float duration() { return duration; }
    float age() { return Math.max(0f, (System.nanoTime() - start) * 1e-9f); }
    Vec3 center() { return center; }
    float size() { return size; }
    float intensity() { return intensity; }
    boolean trails() { return trails; }
    int color() { return color; }

    void submit(ClientLevel world, CameraRenderState camera, SubmitNodeCollector collector) {
        float seconds = age();
        float phase = Math.clamp(seconds / duration, 0f, 1f);
        switch (style) {
            case BLACK_HOLE -> {
                float travel = smooth(.03f, .84f, phase);
                Vec3 point = from.lerp(center, travel).add(Math.sin(phase * 15) * .19 * (1 - travel),
                        Math.sin(phase * 7) * .14 * (1 - travel), Math.cos(phase * 12) * .16 * (1 - travel));
                float thin = Math.max(.015f, 1f - travel);
                draw(collector, camera, point, yaw + turn * phase * 190, phase * 1.7f, turn * phase * 2.4f,
                        thin, thin * (1f + travel * 2.7f), 1f - smooth(.53f, .88f, phase), 0xFFFFFF,
                        (float) Math.sin(phase * 13) * .5f, .43f);
            }
            case GLITCH -> {
                float strength = (1f - phase) * intensity;
                float noise = (float) Math.sin(Math.floor(seconds * 21f) * 9.73 + id());
                Vec3 displaced = from.add(noise * .21 * strength, Math.floor(noise * 3) * .034 * strength, 0);
                float fade = 1f - smooth(.16f, .85f, phase);
                draw(collector, camera, displaced, yaw + noise * 24 * strength, .08f, noise * strength * .19f,
                        1f, 1f - .29f * phase, fade, 0xFFFFFF, noise * .3f, noise * .21f);
                if (trails) {
                    draw(collector, camera, displaced.add(.20 * strength, .05, 0), yaw + noise * 17, 0, .09f,
                            1f, 1.02f, fade * .43f, color, -.21f, .24f);
                    draw(collector, camera, displaced.add(-.19 * strength, -.04, 0), yaw - noise * 19, 0, -.15f,
                            .99f, 1.04f, fade * .37f, 0xFF488E, .29f, -.18f);
                }
            }
            case RAGDOLL -> {
                advance(world, seconds);
                float sinceLanding = landing < 0 ? 0 : seconds - landing;
                float flutter = landing < 0 ? (float)Math.sin(seconds * 9f) * .61f
                        : (float)Math.sin(sinceLanding * 22f) * .73f * (float)Math.exp(-sinceLanding * 6f);
                draw(collector, camera, position, yaw + turn * Math.min(seconds, .74f) * 32f,
                        pitch, roll, 1f, 1f, 1f - smooth(.66f, 1f, phase), 0xFFFFFF, flutter, .35f);
            }
        }
    }

    private void advance(ClientLevel world, float to) {
        while (simulated + .0125f <= to) {
            final float dt = .0125f;
            simulated += dt;
            velocity = velocity.add(0, -14.7 * dt, 0);
            Vec3 next = position.add(velocity.scale(dt));
            var barrier = world.clip(new ClipContext(position, new Vec3(next.x, position.y, next.z),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
            if (barrier.getType() == HitResult.Type.BLOCK) {
                next = new Vec3(position.x, next.y, position.z);
                velocity = velocity.multiply(-.31, 1, -.31);
            }
            float clearance = Math.max(.12f, victim.getBbWidth() * .34f)
                    + halfHeight * .67f * Math.max(0f, (float)Math.cos(pitch));
            var floor = world.clip(new ClipContext(next.add(0, .22, 0), next.add(0, -clearance, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
            if (velocity.y <= 0 && floor.getType() == HitResult.Type.BLOCK) {
                if (landing < 0) landing = simulated;
                next = new Vec3(next.x, floor.getLocation().y + clearance, next.z);
                double rebound = velocity.y < -1.1 ? -velocity.y * .24 : 0;
                velocity = velocity.multiply(.91, 0, .91).add(0, rebound, 0);
            }
            position = next;
            float target = landing < 0 ? Math.min(1.32f, simulated * 3.8f) : 1.55f;
            pitch += (target - pitch) * (landing < 0 ? .09f : .15f);
            float rollTarget = landing < 0 ? turn * .36f : turn * .14f;
            roll += (rollTarget - roll) * .12f;
        }
    }

    private void draw(SubmitNodeCollector collector, CameraRenderState camera, Vec3 point, float yaw, float pitch, float roll,
                      float width, float height, float alpha, int rgb, float flutter, float bend) {
        if (alpha <= .012f) return;
        var relative = point.subtract(camera.pos);
        var pose = new PoseStack();
        pose.translate(relative.x, relative.y, relative.z);
        pose.rotateDegrees(Axis.YP, 180f - yaw);
        pose.rotate(Axis.XP, pitch);
        pose.rotate(Axis.ZP, roll);
        if (skin == null) {
            if (mobModel == null || alpha < .12f) return;
            pose.rotateDegrees(Axis.YP, yaw - 180f);
            float shrink = Math.min(1f, alpha * 3f);
            pose.scale(width * shrink, height * shrink, width * shrink);
            pose.translate(0, -halfHeight, 0);
            if (rgb == 0xFFFFFF) {
                Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(mobModel)
                        .submit(mobModel, pose, collector, camera);
            }
            return;
        }
        pose.scale(-width, -height, width);
        pose.translate(0, -.58, 0);
        var model = getModel(skin.model() == PlayerModelType.SLIM);
        var state = new GhostState();
        state.flutter = flutter;
        state.bend = bend;
        var tint = Math.round(Math.clamp(alpha, 0f, 1f) * 255) << 24 | rgb;
        var texture = skin.body().texturePath();
        collector.submitModel(model, state, pose, RenderTypes.entityTranslucent(texture),
                LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, tint, null, 0);
    }

    private static GhostModel getModel(boolean slim) {
        var models = Minecraft.getInstance().getEntityModels();
        if (cachedModels != models) {
            cachedModels = models;
            wideModel = new GhostModel(models, false);
            slimModel = new GhostModel(models, true);
        }
        return slim ? slimModel : wideModel;
    }

    private static float smooth(float a, float b, float value) {
        float t = Math.clamp((value - a) / (b - a), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private static final class GhostState extends AvatarRenderState {
        float flutter, bend;
    }

    private static final class GhostModel extends PlayerModel {
        GhostModel(EntityModelSet set, boolean slim) {
            super(set.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim);
        }

        @Override public void setupAnim(AvatarRenderState source) {
            resetPose();
            if (!(source instanceof GhostState state)) return;
            float swing = state.flutter, bend = state.bend;
            head.xRot = -.14f + swing * .20f;
            head.zRot = -.13f + swing * .29f;
            leftArm.setRotation(.48f + swing, -.22f, -.29f - bend);
            rightArm.setRotation(.26f - swing * .81f, .22f, .32f + bend);
            leftLeg.setRotation(-.18f - bend + swing * .61f, -.13f, -.12f);
            rightLeg.setRotation(.11f - bend * .6f - swing * .73f, .14f, .15f);
        }
    }
}
