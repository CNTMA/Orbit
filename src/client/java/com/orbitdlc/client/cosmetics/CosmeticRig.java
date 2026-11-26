package com.orbitdlc.client.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import org.joml.Matrix4f;

import java.util.Locale;

record CosmeticRig(Matrix4f body, Matrix4f head, Matrix4f leftArm, Matrix4f rightArm,
                   Matrix4f leftLeg, Matrix4f rightLeg) {
    static boolean binds(Cosmetics.Entry entry) {
        if (!entry.id().contains("/meow/")) return false;
        return switch (entry.category()) {
            case "Outfits", "Tops", "Pants", "Shoes", "Arms" -> true;
            default -> false;
        };
    }

    static CosmeticRig capture(PlayerModel model, Matrix4f bind) {
        var inverseBind = new Matrix4f(bind).invert();
        return new CosmeticRig(delta(model.body, bind, inverseBind), delta(model.head, bind, inverseBind),
                delta(model.leftArm, bind, inverseBind), delta(model.rightArm, bind, inverseBind),
                delta(model.leftLeg, bind, inverseBind), delta(model.rightLeg, bind, inverseBind));
    }

    private static Matrix4f delta(ModelPart part, Matrix4f bind, Matrix4f inverseBind) {
        var resting = part.getInitialPose();
        var rest = new Matrix4f().translation(resting.x() / 16f, resting.y() / 16f, resting.z() / 16f)
                .rotateZYX(resting.zRot(), resting.yRot(), resting.xRot())
                .scale(resting.xScale(), resting.yScale(), resting.zScale());
        var live = new PoseStack();
        part.translateAndRotate(live);
        return new Matrix4f(inverseBind).mul(live.last().pose()).mul(rest.invert()).mul(bind);
    }

    Matrix4f forBone(String name, Matrix4f inherited) {
        return switch (name.toLowerCase(Locale.ROOT).replace("_", "")) {
            case "body", "torso", "armorbody" -> body;
            case "head", "armorhead" -> head;
            case "armleft", "leftarm" -> leftArm;
            case "armright", "rightarm" -> rightArm;
            case "legleft", "leftleg", "footleft", "leftfoot" -> leftLeg;
            case "legright", "rightleg", "footright", "rightfoot" -> rightLeg;
            default -> inherited;
        };
    }
}