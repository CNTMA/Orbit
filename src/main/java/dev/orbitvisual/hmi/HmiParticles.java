package dev.orbitvisual.hmi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.orbitvisual.OrbitVisual;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import org.joml.Vector3f;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;

/** Item-local glow sprites and screen-space petals emitted by item_pose.lua. */
public final class HmiParticles {
    private static final ArrayList<Particle> active = new ArrayList<>();
    private static final LuaValue token = LuaValue.userdataOf(active);

    private HmiParticles() {}
    static LuaValue token() { return token; }
    static void clear() { active.clear(); }

    static void install(LuaTable globals) {
        var texture = new LuaTable();
        HmiLua.method(texture, "of", args -> {
            String path = args.arg(3).checkjstring();
            Identifier id = path.equals("textures/particle/firefly.png")
                    ? Identifier.withDefaultNamespace(path)
                    : OrbitVisual.id(path.replace("textures/particle/", "textures/hmi/particle/"));
            return LuaValue.userdataOf(id);
        });
        globals.set("Texture", texture);
        var manager = new LuaTable();
        HmiLua.method(manager, "addParticle", args -> {
            active.add(new Particle(args));
            return LuaValue.NONE;
        });
        globals.set("particleManager", manager);
    }

    public static void draw(PoseStack pose, SubmitNodeCollector collector, InteractionHand hand,
                            boolean itemSpace, int light, float deltaTime) {
        for (var it = active.iterator(); it.hasNext();) {
            var particle = it.next();
            if (particle.hand != hand || particle.itemSpace != itemSpace) continue;
            particle.submit(pose, collector, light);
            if (particle.tick(deltaTime)) it.remove();
        }
    }

    private static final class Particle {
        private final boolean gravity, itemSpace, additive, singleFrame;
        private final Identifier texture;
        private final InteractionHand hand;
        private final float scale;
        private final LuaValue ticker;
        private final LuaTable motion = new LuaTable();
        private boolean born;
        private float time, alpha;
        private double x, y, z, dx, dy, dz;
        private final float rx, ry, rz;

        private Particle(Varargs a) {
            gravity = a.arg(3).checkboolean();
            x = a.arg(4).checkdouble();
            y = a.arg(5).checkdouble();
            z = a.arg(6).checkdouble();
            dx = a.arg(7).checkdouble();
            dy = a.arg(8).checkdouble();
            dz = a.arg(9).checkdouble();
            rx = (float) Math.toRadians(a.arg(10).checkdouble());
            ry = (float) Math.toRadians(a.arg(11).checkdouble());
            rz = (float) Math.toRadians(a.arg(12).checkdouble());
            scale = (float) a.arg(16).checkdouble();
            texture = (Identifier) a.arg(17).checkuserdata(Identifier.class);
            itemSpace = "ITEM".equals(a.arg(18).checkjstring());
            hand = (InteractionHand) a.arg(19).checkuserdata(InteractionHand.class);
            singleFrame = "SPAWN".equals(a.arg(20).checkjstring());
            additive = "ADDITIVE".equals(a.arg(21).checkjstring());
            time = (float) a.arg(22).checkdouble();
            alpha = (float) a.arg(23).checkdouble();
            ticker = a.arg(24);
        }

        private boolean tick(float dt) {
            float step = dt * 30;
            time = Math.max(0, time - 0.1f * step);
            x += dx * step;
            y += dy * step;
            z += dz * step;
            double drag = Math.pow(0.9, step);
            dx *= drag;
            dy = dy * drag - (gravity ? 0.01 * step : 0);
            dz *= drag;
            if (born && time <= 0) {
                if (singleFrame) return true;
                alpha -= 10 * step;
            }
            born = true;
            if (ticker.isfunction()) {
                motion.set("dx", LuaValue.valueOf(dx));
                motion.set("dy", LuaValue.valueOf(dy));
                motion.set("dz", LuaValue.valueOf(dz));
                ticker.call(motion);
                dx = motion.get("dx").checkdouble();
                dy = motion.get("dy").checkdouble();
                dz = motion.get("dz").checkdouble();
            }
            return alpha <= 0;
        }

        private void submit(PoseStack pose, SubmitNodeCollector collector, int light) {
            if (!born) return;
            pose.pushPose();
            try {
                pose.translate(x, y, z);
                var matrix = pose.last().pose();
                var position = matrix.getTranslation(new Vector3f());
                var size = matrix.getScale(new Vector3f()).mul(scale);
                matrix.identity().translate(position).scale(size).rotate(Minecraft.getInstance().gameRenderer.mainCamera().rotation())
                        .rotateXYZ(rx, ry, rz);
                int opacity = Math.clamp((int) alpha, 0, 255);
                var layer = additive ? RenderTypes.eyes(texture) : RenderTypes.entityTranslucent(texture);
                collector.submitCustomGeometry(pose, layer, (p, vertices) -> {
                    vertex(vertices, p, 0.25f, 0.25f, 1, 0, opacity, light);
                    vertex(vertices, p, -0.25f, 0.25f, 0, 0, opacity, light);
                    vertex(vertices, p, -0.25f, -0.25f, 0, 1, opacity, light);
                    vertex(vertices, p, 0.25f, -0.25f, 1, 1, opacity, light);
                });
            } finally {
                pose.popPose();
            }
        }

        private static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y,
                                   float u, float v, int alpha, int light) {
            out.addVertex(pose, x, y, 0).setColor(255, 255, 255, alpha).setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
        }
    }
}
