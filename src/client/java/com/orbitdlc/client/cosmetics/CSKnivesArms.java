package com.orbitdlc.client.cosmetics;

import com.geckolib.cache.model.BakedGeoModel;
import com.geckolib.cache.model.GeoBone;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelType;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class CSKnivesArms {
    private static final Arms WIDE = Arms.bake(false);
    private static final Arms SLIM = Arms.bake(true);

    private CSKnivesArms() {}

    static void submit(PoseStack pose, SubmitNodeCollector collector, BakedGeoModel model, AvatarRenderState avatar,
                       HumanoidArm holdingArm, boolean supportHand, CosmeticMotion motion, float seconds, int light) {
        for (var root : model.topLevelBones()) {
            submitBone(pose, collector, root, new Matrix4f(), avatar, holdingArm, supportHand, motion, seconds, light);
        }
    }

    private static void submitBone(PoseStack pose, SubmitNodeCollector collector, GeoBone bone, Matrix4f parent,
                                   AvatarRenderState avatar, HumanoidArm holdingArm, boolean supportHand,
                                   CosmeticMotion motion, float seconds, int light) {
        var transform = CosmeticPreview.boneTransform(bone, parent, motion, seconds, false);
        if ("righthand".equals(bone.name())) {
            submitArm(pose, collector, bone, transform, avatar, holdingArm, holdingArm == HumanoidArm.LEFT, 1, light);
            return;
        }
        if ("lefthand".equals(bone.name())) {
            if (supportHand) {
                submitArm(pose, collector, bone, transform, avatar, holdingArm.getOpposite(),
                        holdingArm == HumanoidArm.LEFT, -1, light);
            }
            return;
        }
        for (var child : bone.children()) {
            submitBone(pose, collector, child, transform, avatar, holdingArm, supportHand, motion, seconds, light);
        }
    }

    private static void submitArm(PoseStack pose, SubmitNodeCollector collector, GeoBone bone, Matrix4f transform,
                                  AvatarRenderState avatar, HumanoidArm arm, boolean mirrored, int side, int light) {
        boolean right = arm == HumanoidArm.RIGHT;
        boolean sleeve = right ? avatar.showRightSleeve : avatar.showLeftSleeve;
        var arms = avatar.skin.model() == PlayerModelType.SLIM ? SLIM : WIDE;
        var part = right ? (sleeve ? arms.rightSleeve : arms.right) : (sleeve ? arms.leftSleeve : arms.left);
        var grip = transform.transformPosition(bone.pivotX() / 16f, bone.pivotY() / 16f, bone.pivotZ() / 16f, new Vector3f());
        // The source rigs animate a grip. Aim the rigid Minecraft forearm back toward the camera from that grip.
        var shoulderToGrip = new Vector3f(grip).sub(side * 0.67f, -0.92f, -0.21f);
        float length = shoulderToGrip.length();
        if (length < 0.01f) return;
        var y = shoulderToGrip.div(length);
        var x = transform.transformDirection(1f, 0f, 0f, new Vector3f()).normalize();
        var z = x.cross(y, new Vector3f());
        if (z.lengthSquared() < 0.01f) {
            transform.transformDirection(0f, 0f, 1f, x).cross(y, z);
        }
        z.normalize();
        y.cross(z, x);
        var rotation = new Matrix3f().setColumn(0, x).setColumn(1, y).setColumn(2, z);
        pose.pushPose();
        try {
            pose.translate(grip.x, grip.y, grip.z);
            pose.mulPose(new Matrix4f().set(rotation));
            pose.scale(mirrored ? -0.74f : 0.74f, length / (11.7f / 16f), 0.74f);
            pose.translate((right ? 1 : -1) * (arms.slim ? 0.5f : 1f) / 16f, -9.7f / 16f, 0);
            collector.submitModelPart(part, pose, RenderTypes.entityTranslucent(avatar.skin.body().texturePath()),
                    light, OverlayTexture.NO_OVERLAY, null);
        } finally {
            pose.popPose();
        }
    }

    private record Arms(boolean slim, ModelPart right, ModelPart rightSleeve, ModelPart left, ModelPart leftSleeve) {
        static Arms bake(boolean slim) {
            return new Arms(slim, bakeArm(slim, true, false), bakeArm(slim, true, true),
                    bakeArm(slim, false, false), bakeArm(slim, false, true));
        }

        private static ModelPart bakeArm(boolean slim, boolean right, boolean sleeve) {
            var root = LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, slim), 64, 64).bakeRoot();
            var arm = root.getChild(right ? "right_arm" : "left_arm");
            arm.setPos(0, 0, 0);
            arm.getChild(right ? "right_sleeve" : "left_sleeve").visible = sleeve;
            return arm;
        }
    }
}
