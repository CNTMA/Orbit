package dev.orbitvisual.module;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** A posed copy of the base skin mesh. It remains valid after the entity leaves the level. */
record KillModel(Identifier texture, List<Part> parts, int vertices) {
    record Vertex(float x, float y, float z, float u, float v, float light) {}
    record Part(String name, List<Vertex> mesh, Vector3f min, Vector3f max) {
        Vector3f center() { return min.lerp(max, .5f, new Vector3f()); }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static KillModel capture(Minecraft client, LivingEntity victim, float width, float height) {
        var dispatcher = client.getEntityRenderDispatcher();
        if (dispatcher.getRenderer(victim) instanceof LivingEntityRenderer renderer) {
            try {
                var state = (LivingEntityRenderState)dispatcher.extractEntity(victim, 1);
                state.deathTime = 0;
                state.hasRedOverlay = false;
                var model = (EntityModel)renderer.getModel();
                var all = model.root().getAllParts();
                var poses = new PartPose[all.size()];
                var flags = new int[all.size()];
                for (int i = 0; i < all.size(); i++) {
                    var part = all.get(i);
                    poses[i] = part.storePose();
                    flags[i] = (part.visible ? 1 : 0) | (part.skipDraw ? 2 : 0);
                }
                try {
                    model.setupAnim(state);
                    var pose = new PoseStack();
                    pose.rotate(Axis.YP.rotationDegrees(180 - state.bodyRot));
                    pose.scale(-state.scale, -state.scale, state.scale);
                    pose.translate(0, -1.501, 0);
                    var groups = new LinkedHashMap<String, ArrayList<Vertex>>();
                    var root = model.root();
                    int[] count = {0};
                    root.visit(pose, (transform, path, index, cube) -> {
                        if (count[0] + cube.polygons.length * 4 > 16000) return;
                        var node = root;
                        String group = "body";
                        for (String name : path.split("/")) {
                            if (name.isEmpty()) continue;
                            if (!node.visible) return;
                            node = node.getChild(name);
                            if (group.equals("body") && joint(name)) group = name;
                        }
                        if (!node.visible || node.skipDraw) return;
                        var vertices = groups.computeIfAbsent(group, k -> new ArrayList<>());
                        var v = new Vector3f();
                        for (var face : cube.polygons) {
                            if (face.vertices().length != 4) continue;
                            var normal = transform.pose().transformDirection(face.normal(), v).normalize();
                            float light = .81f + .18f * normal.y - .04f * normal.z;
                            for (var corner : face.vertices()) {
                                transform.pose().transformPosition(corner.worldX(), corner.worldY(), corner.worldZ(), v);
                                vertices.add(new Vertex(v.x, v.y, v.z, corner.u(), corner.v(), light));
                                count[0]++;
                            }
                        }
                    });
                    var parts = new ArrayList<Part>();
                    groups.forEach((name, mesh) -> { if (!mesh.isEmpty()) parts.add(part(name, mesh)); });
                    if (!parts.isEmpty()) return new KillModel(renderer.getTextureLocation(state), List.copyOf(parts), count[0]);
                } finally {
                    for (int i = 0; i < all.size(); i++) {
                        ModelPart part = all.get(i);
                        part.loadPose(poses[i]);
                        part.visible = (flags[i] & 1) != 0;
                        part.skipDraw = (flags[i] & 2) != 0;
                    }
                }
            } catch (RuntimeException e) {
                OrbitVisual.LOGGER.debug("Using a silhouette for kill effect on {}", victim.getType(), e);
            }
        }
        return silhouette(width, height);
    }

    private static boolean joint(String name) {
        return name.contains("head") || name.contains("arm") || name.contains("leg") || name.contains("wing")
                || name.contains("tentacle") || name.contains("tail");
    }

    private static Part part(String name, List<Vertex> mesh) {
        var lo = new Vector3f(Float.POSITIVE_INFINITY);
        var hi = new Vector3f(Float.NEGATIVE_INFINITY);
        for (var v : mesh) {
            lo.set(Math.min(lo.x, v.x), Math.min(lo.y, v.y), Math.min(lo.z, v.z));
            hi.set(Math.max(hi.x, v.x), Math.max(hi.y, v.y), Math.max(hi.z, v.z));
        }
        return new Part(name, List.copyOf(mesh), lo, hi);
    }

    // Renderers such as slimes and custom non-living renderers can use an empty base mesh.
    private static KillModel silhouette(float width, float height) {
        var parts = new ArrayList<Part>();
        box(parts, "body", 0, height * .54f, width * .54f, height * .37f);
        box(parts, "head", 0, height * .84f, width * .48f, height * .27f);
        for (int side : new int[]{-1, 1}) {
            box(parts, "arm" + side, width * .37f * side, height * .52f, width * .21f, height * .38f);
            box(parts, "leg" + side, width * .15f * side, height * .18f, width * .25f, height * .36f);
        }
        return new KillModel(null, List.copyOf(parts), parts.size() * 24);
    }
    private static void box(List<Part> parts, String name, float x, float y, float w, float h) {
        var mesh = new ArrayList<Vertex>();
        int[] faces = {0,2,3,1, 4,5,7,6, 0,4,6,2, 1,3,7,5, 0,1,5,4, 2,6,7,3};
        for (int i = 0; i < faces.length; i++) {
            int n = faces[i];
            mesh.add(new Vertex(x + ((n & 1) - .5f) * w, y + ((n >> 1 & 1) - .5f) * h,
                    ((n >> 2 & 1) - .5f) * w, 0, 0, .66f + (i / 4) * .055f));
        }
        parts.add(part(name, mesh));
    }
}
