package dev.orbitvisual.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.ModelPart.Polygon;
import net.minecraft.client.model.geom.ModelPart.Vertex;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

import java.util.Set;

import static dev.orbitvisual.cosmetic.CosmeticModels.*;

final class DragonWingsModel {
    // Endpoints of the five fingers in pixels relative to the wrist.
    private static final float[] TIP_X = {-5.6f, 2.4f, 11.7f, 19.5f, 25.2f};
    private static final float[] TIP_Y = {11.6f, 15.4f, 14.8f, 9.6f, 1.8f};
    private static final float[] TIP_Z = {1.5f, 3.4f, 3.9f, 2.8f, .9f};
    private static final int STRIPS = 4;

    static ModelPart create() {
        var root = new MeshDefinition().getRoot();
        for (int side : new int[]{-1, 1}) {
            var wing = joint(root, side < 0 ? "left" : "right", pose(side * 1.65f, .3f, .2f, 3, -side * 14, 0));
            rod(wing, "upper_arm", 0, 0, 0, side * 4.1f, -2.0f, .9f, 2.1f, 0);
            rod(wing, "forearm", side * 4.1f, -2, .9f, side * 6.9f, -8.1f, 1.7f, 1.7f, 1);
            var wrist = joint(wing, "wrist", PartPose.offset(side * 6.9f, -8.1f, 1.7f));
            for (int i = 0; i < TIP_X.length; i++) {
                var middle = surface(i, 0, .52f, side);
                var end = surface(i, 0, 1, side);
                float radius = i == 4 ? 1.30f : .91f;
                rod(wrist, "knuckle" + i, 0, 0, 0, middle.x, middle.y, middle.z, radius, i == 4 ? 1 : 0);
                rod(wrist, "finger" + i, middle.x, middle.y, middle.z, end.x, end.y, end.z, radius * .62f, 2);
                rod(wrist, "talon" + i, end.x, end.y, end.z, end.x + side * .56f, end.y + .91f, end.z + .2f, .40f, 5);
            }
            rod(wrist, "thumb", 0, 0, 0, -side * .7f, -2.7f, .25f, .95f, 1);
            rod(wrist, "thumb_claw", -side * .7f, -2.7f, .25f, side * .32f, -3.8f, .05f, .49f, 5);
            var web = CubeListBuilder.create();
            for (int i = 0; i < (TIP_X.length - 1) * STRIPS * 2; i++) {
                web.addBox(-1, -1, 0, 2, 2, .25f, Set.of(Direction.NORTH, Direction.SOUTH));
            }
            wrist.addOrReplaceChild("web", web, PartPose.ZERO);
        }
        var model = root.bake(256, 256);
        for (int side : new int[]{-1, 1}) {
            var web = model.getChild(side < 0 ? "left" : "right").getChild("wrist").getChild("web");
            web.visit(new PoseStack(), (pose, path, i, cube) -> {
                int panel = i / (STRIPS * 2);
                float u = (i / 2 % STRIPS) / (float) STRIPS, v = u + 1f / STRIPS;
                float inner = i % 2 == 0 ? .045f : .52f, outer = i % 2 == 0 ? .52f : 1;
                int tile = panel % 2 == 0 ? 3 : 4;
                var a = point(panel, u, inner, side, tile);
                var b = point(panel, v, inner, side, tile);
                var c = point(panel, v, outer, side, tile);
                var d = point(panel, u, outer, side, tile);
                var normal = new Vector3f(b.x()-a.x(), b.y()-a.y(), b.z()-a.z())
                        .cross(d.x()-a.x(), d.y()-a.y(), d.z()-a.z()).normalize();
                cube.polygons[0] = new Polygon(new Vertex[]{a,b,c,d}, normal);
                cube.polygons[1] = new Polygon(new Vertex[]{d,c,b,a}, new Vector3f(normal).negate());
            });
        }
        return model;
    }

    private static Vector3f surface(int finger, float u, float radius, int side) {
        int next = Math.min(finger + 1, TIP_X.length - 1);
        float arch = (float) Math.sin(Math.PI * u);
        float r = radius * (1 - .25f * arch * radius * radius);
        float bend = (float) Math.sin(Math.PI * r);
        return new Vector3f(side * (TIP_X[finger] + u * (TIP_X[next] - TIP_X[finger])) * r,
                (TIP_Y[finger] + u * (TIP_Y[next] - TIP_Y[finger])) * r - 1.45f * bend,
                (TIP_Z[finger] + u * (TIP_Z[next] - TIP_Z[finger])) * r + bend * (1.1f + arch * 1.45f));
    }

    private static Vertex point(int finger, float u, float radius, int side, int tile) {
        var p = surface(finger, u, radius, side);
        return new Vertex(p.x, p.y, p.z, ((tile % 4) * 64 + 2 + u * 56) / 256,
                ((tile / 4) * 64 + 2 + radius * 54) / 256);
    }

    private static void rod(PartDefinition parent, String name, float x, float y, float z,
                            float ex, float ey, float ez, float width, int tile) {
        float dx = ex-x, dy = ey-y, dz = ez-z, len = (float) Math.sqrt(dx*dx+dy*dy+dz*dz);
        var bone = box(CubeListBuilder.create(), tile, -width/2, -.09f, -width/2, width, len+.18f, width);
        parent.addOrReplaceChild(name, bone, PartPose.offsetAndRotation(x, y, z,
                (float) Math.asin(dz/len), 0, (float) Math.atan2(-dx,dy)));
    }

    static void animate(ModelPart root, float time, float walk, float flying) {
        float beat = time * .24f, wingbeat = (float)Math.sin(beat);
        float breadth = .09f + walk * .12f + flying * .44f;
        for (int side : new int[]{-1, 1}) {
            var wing = root.getChild(side < 0 ? "left" : "right");
            wing.yRot = -side * (.35f + breadth * wingbeat);
            wing.zRot = side * (-.08f + breadth * .38f * (float)Math.cos(beat));
            wing.xRot = .06f + .06f * (float)Math.sin(beat - .65f);
            var wrist = wing.getChild("wrist");
            wrist.yRot = -side * (.12f + breadth * .9f * (float)Math.sin(beat - .90f));
            wrist.zRot = side * (.075f + breadth * .31f * (float)Math.sin(beat - 1.4f));
        }
    }
}
