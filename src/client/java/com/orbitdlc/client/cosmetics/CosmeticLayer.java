package com.orbitdlc.client.cosmetics;

import com.geckolib.cache.GeckoLibResources;
import com.geckolib.cache.model.BakedGeoModel;
import com.geckolib.cache.model.GeoBone;
import com.geckolib.cache.model.cuboid.CuboidGeoBone;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.module.combat.TargetHud3D;
import com.orbitdlc.client.module.player.ChinaHat;
import com.orbitdlc.client.social.OrbitBadges;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

public final class CosmeticLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public CosmeticLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state,
                       float yaw, float pitch) {
        var player = Minecraft.getInstance().player;
        if (player == null || state.isInvisible) return;
        TargetHud3D.INSTANCE.submitHighlight(pose, collector, getParentModel(), state);
        boolean local = state.id == player.getId();
        var equipped = local ? Cosmetics.equipped()
                : player.level().getEntity(state.id) instanceof net.minecraft.world.entity.player.Player remote
                        ? OrbitBadges.outfit(remote.getUUID()) : java.util.List.<Cosmetics.Entry>of();
        boolean hat = local && ChinaHat.INSTANCE.isEnabled();
        if (equipped.isEmpty() && !hat) return;
        var playerModel = getParentModel();
        playerModel.setupAnim(state);
        if (hat) {
            pose.pushPose();
            try {
                playerModel.head.translateAndRotate(pose);
                ChinaHat.INSTANCE.submit(pose, collector);
            } finally {
                pose.popPose();
            }
        }
        double seconds = System.nanoTime() * 1e-9;
        for (var entry : equipped) {
            if (SwordCosmetics.CATEGORY.equals(entry.category())) continue;
            var placement = entry.placement();
            boolean head = placement == null ? entry.category().equals("Hats") || entry.category().equals("Masks") : placement.head();
            var texture = OrbitDLC.id("textures/" + entry.id() + ".png");
            pose.pushPose();
            try {
                if (placement != null && placement.mesh()) {
                    var mesh = CosmeticMesh.get(entry.id());
                    if (entry.id().equals("cosmetics/shoes/eternity/airforce")) {
                        for (var leg : java.util.List.of(playerModel.leftLeg, playerModel.rightLeg)) {
                            pose.pushPose();
                            try {
                                leg.translateAndRotate(pose);
                                mesh.submit(pose, collector, texture, light);
                            } finally {
                                pose.popPose();
                            }
                        }
                    } else {
                        (head ? playerModel.head : playerModel.body).translateAndRotate(pose);
                        mesh.submit(pose, collector, texture, light);
                    }
                    continue;
                }
                var model = GeckoLibResources.getBakedModels().getModel(OrbitDLC.id(entry.id()));
                if (model.isMissingno()) continue;
                boolean followsLimbs = placement != null && CosmeticRig.binds(entry);
                if (!followsLimbs) (head ? playerModel.head : playerModel.body).translateAndRotate(pose);
                CosmeticRig rig = null;
                if (placement != null) {
                    var bind = new PoseStack();
                    bind.rotateDegrees(Axis.ZP, 180f);
                    bind.translate(placement.x(), placement.y(), placement.z());
                    bind.rotateDegrees(Axis.YP, placement.yaw());
                    bind.rotateDegrees(Axis.XP, placement.pitch());
                    bind.rotateDegrees(Axis.ZP, placement.roll());
                    bind.scale(placement.scale(), placement.scale(), placement.scale());
                    if (followsLimbs) rig = CosmeticRig.capture(playerModel, bind.last().pose());
                    pose.mulPose(bind.last().pose());
                } else if (entry.category().equals("Pets")) {
                    pose.rotateDegrees(Axis.ZP, 180f);
                    pose.translate(0.48f, 0.12f, 0f);
                    pose.scale(0.7f, 0.7f, 0.7f);
                } else {
                    pose.rotateDegrees(Axis.ZP, 180f);
                    pose.translate(0f, -24f / 16f, 0f);
                }
                float frame = placement == null ? 0f : placement.textureOffset(seconds);
                submitGeometry(pose, collector, model, texture, CosmeticMotion.byId(entry.id()), seconds,
                        true, light, OverlayTexture.NO_OVERLAY, null, frame, rig);
            } finally {
                pose.popPose();
            }
        }
    }

    static void submitGeometry(PoseStack pose, SubmitNodeCollector collector, BakedGeoModel model, Identifier texture,
                               CosmeticMotion motion, double seconds, boolean loop, int light, int overlay) {
        submitGeometry(pose, collector, model, texture, motion, seconds, loop, light, overlay, null);
    }

    static void submitGeometry(PoseStack pose, SubmitNodeCollector collector, BakedGeoModel model, Identifier texture,
                               CosmeticMotion motion, double seconds, boolean loop, int light, int overlay,
                               String hiddenBone) {
        submitGeometry(pose, collector, model, texture, motion, seconds, loop, light, overlay, hiddenBone, 0f, null);
    }

    private static void submitGeometry(PoseStack pose, SubmitNodeCollector collector, BakedGeoModel model,
                                       Identifier texture, CosmeticMotion motion, double seconds, boolean loop,
                                       int light, int overlay, String hiddenBone, float frame, CosmeticRig rig) {
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture), (captured, vertices) -> {
            var modelPose = new PoseStack();
            modelPose.last().pose().set(captured.pose());
            modelPose.last().normal().set(captured.normal());
            var identity = new Matrix4f();
            VertexConsumer out = frame == 0 ? vertices : new CosmeticTextureFrame(vertices, frame);
            for (var bone : model.topLevelBones()) {
                renderBone(modelPose, out, bone, identity, motion, seconds, loop, light, overlay,
                        hiddenBone, rig, rig == null ? null : rig.body());
            }
        });
    }

    private static void renderBone(PoseStack pose, VertexConsumer vertices, GeoBone bone, Matrix4f parent,
                                   CosmeticMotion motion, double seconds, boolean loop, int light, int overlay,
                                   String hiddenBone, CosmeticRig rig, Matrix4f parentRig) {
        if (bone.name().equals(hiddenBone)) return;
        var transform = CosmeticPreview.boneTransform(bone, parent, motion, seconds, loop);
        var part = rig == null ? null : rig.forBone(bone.name(), parentRig);
        if (bone instanceof CuboidGeoBone cuboid) {
            var placed = part == null ? transform : new Matrix4f(part).mul(transform);
            for (var cube : cuboid.cubes) {
                pose.pushPose();
                try {
                    pose.mulPose(placed);
                    cube.render(pose, vertices, light, overlay, -1);
                } finally {
                    pose.popPose();
                }
            }
        }
        for (var child : bone.children()) {
            renderBone(pose, vertices, child, transform, motion, seconds, loop, light, overlay, hiddenBone, rig, part);
        }
    }
}
