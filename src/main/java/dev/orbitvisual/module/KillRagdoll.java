package dev.orbitvisual.module;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Random;

/** Two Verlet points define each rigid bone. Shoulder and hip constraints attach them to the torso. */
final class KillRagdoll {
    private static final class Node {
        final Vector3f rest, position, previous, lastFrame;
        final float radius;
        float floor;
        Node(Vector3f at, Vector3f kick, float radius) {
            rest = new Vector3f(at);
            position = new Vector3f(at);
            previous = at.sub(kick, new Vector3f());
            lastFrame = new Vector3f(at);
            this.radius = radius;
        }
    }
    private record Joint(Node a, Node b, float length) {
        Joint(Node a, Node b) { this(a, b, a.rest.distance(b.rest)); }
        void solve() {
            float distance = a.position.distance(b.position);
            if (distance < .00001f) return;
            float k = .5f * (distance - length) / distance;
            float x = (b.position.x - a.position.x) * k;
            float y = (b.position.y - a.position.y) * k;
            float z = (b.position.z - a.position.z) * k;
            a.position.add(x, y, z);
            b.position.sub(x, y, z);
        }
    }
    private final Node[] nodes;
    private final ArrayList<Joint> joints = new ArrayList<>();

    KillRagdoll(KillModel model, Vec3 impact, int seed) {
        int root = 0;
        for (int i = 0; i < model.parts().size(); i++) if (model.parts().get(i).name().equals("body")) root = i;
        var core = model.parts().get(root).center();
        nodes = new Node[model.parts().size() * 2];
        var rng = new Random(seed);
        var direction = new Vector3f((float)impact.x, 0, (float)impact.z);
        if (direction.lengthSquared() < .0001f) direction.set(0, 0, 1);
        direction.normalize();
        for (int i = 0; i < model.parts().size(); i++) {
            var part = model.parts().get(i);
            var center = part.center();
            var size = part.max().sub(part.min(), new Vector3f());
            int axis = size.maxComponent();
            float length = Math.max(.035f, size.get(axis) * .40f);
            var offset = new Vector3f().setComponent(axis, length);
            if (core.get(axis) < center.get(axis)) offset.negate();
            float radius = Math.clamp(size.get((axis + 1) % 3) * .31f, .045f, .35f);
            for (int end = 0; end < 2; end++) {
                var at = center.fma(end == 0 ? 1f : -1f, offset, new Vector3f());
                var kick = direction.mul(.065f + .11f * Math.clamp(at.y, 0, 2), new Vector3f());
                kick.add((rng.nextFloat() - .5f) * .09f, .09f + rng.nextFloat() * .08f, (rng.nextFloat() - .5f) * .09f);
                nodes[2 * i + end] = new Node(at, kick, radius);
            }
            joints.add(new Joint(nodes[2*i], nodes[2*i+1]));
        }
        for (int i = 0; i < nodes.length; i += 2) {
            if (i == 2 * root) continue;
            joints.add(new Joint(nodes[2*root], nodes[i]));
            joints.add(new Joint(nodes[2*root+1], nodes[i]));
        }
    }

    void step(ClientLevel level, LocalPlayer player, Vec3 origin) {
        for (var node : nodes) {
            var pos = node.position;
            node.lastFrame.set(pos);
            float drag = pos.y <= node.floor + .015f ? .69f : .985f;
            float dx = (pos.x - node.previous.x) * drag, dz = (pos.z - node.previous.z) * drag;
            float dy = (pos.y - node.previous.y) * .985f - .046f;
            node.previous.set(pos);
            // Sweep against blocks first. Then cache the local floor for the joint iterations.
            Vec3 from = origin.add(pos.x, pos.y, pos.z);
            var wall = level.clip(new ClipContext(from, from.add(dx, dy, dz), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (wall.getType() == HitResult.Type.BLOCK) {
                var contact = wall.getLocation().subtract(origin);
                var face = wall.getDirection();
                pos.set((float)contact.x + face.getStepX() * .025f, (float)contact.y + face.getStepY() * .025f,
                        (float)contact.z + face.getStepZ() * .025f);
            } else pos.add(dx, dy, dz);
            Vec3 start = origin.add(pos.x, Math.max(node.lastFrame.y, pos.y) + node.radius, pos.z);
            var ground = level.clip(new ClipContext(start, start.add(0, -2 - node.radius, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            node.floor = ground.getType() == HitResult.Type.BLOCK
                    ? (float)(ground.getLocation().y - origin.y) + node.radius : Float.NEGATIVE_INFINITY;
        }
        for (int pass = 0; pass < 6; pass++) {
            for (var joint : joints) joint.solve();
            for (var node : nodes) node.position.y = Math.max(node.position.y, node.floor);
        }
    }

    Matrix4f[] pose(float partial) {
        var result = new Matrix4f[nodes.length / 2];
        for (int i = 0; i < result.length; i++) {
            var a = nodes[2*i];
            var b = nodes[2*i+1];
            var pivot = a.lastFrame.lerp(a.position, partial, new Vector3f());
            var axis = b.lastFrame.lerp(b.position, partial, new Vector3f()).sub(pivot);
            var original = b.rest.sub(a.rest, new Vector3f()).normalize();
            var rotation = new Quaternionf();
            if (axis.lengthSquared() > .000001f) rotation.rotationTo(original, axis.normalize());
            result[i] = new Matrix4f().translation(pivot).rotate(rotation).translate(-a.rest.x, -a.rest.y, -a.rest.z);
        }
        return result;
    }
}
