package dev.orbitvisual.hmi;

import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.MissingItemModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

import java.util.ArrayList;

public final class HmiModels {
    private static final ThreadLocal<HmiModelPose> ACTIVE = new ThreadLocal<>();

    private HmiModels() {}

    public static ItemModel heldModel(ItemStack stack, ItemModel fallback) {
        var id = stack.get(DataComponents.ITEM_MODEL);
        if (id == null || !id.getNamespace().equals("minecraft")) return fallback;
        var model = Minecraft.getInstance().getModelManager().getItemModel(OrbitVisual.id("hmi/" + id.getPath()));
        return model instanceof MissingItemModel ? fallback : model;
    }

    public static HmiModelPose enter(HmiModelPose pose) {
        var previous = ACTIVE.get();
        ACTIVE.set(pose);
        return previous;
    }

    public static void restore(HmiModelPose previous) {
        if (previous == null) ACTIVE.remove();
        else ACTIVE.set(previous);
    }

    public static ItemQuads animate(ItemQuads source) {
        var pose = ACTIVE.get();
        if (pose == null) return source;
        var original = source.all();
        ArrayList<BakedQuad> animated = null;
        for (int i = 0; i < original.size(); i++) {
            Matrix4fc transform = pose.matrix(i);
            if (transform == null) continue;
            if (animated == null) animated = new ArrayList<>(original);
            var q = original.get(i);
            animated.set(i, new BakedQuad(
                    transform.transformPosition(q.position0(), new Vector3f()), transform.transformPosition(q.position1(), new Vector3f()),
                    transform.transformPosition(q.position2(), new Vector3f()), transform.transformPosition(q.position3(), new Vector3f()),
                    q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(),
                    Direction.rotate(transform, q.direction()), q.materialInfo()));
        }
        return animated == null ? source : ItemQuads.split(animated);
    }
}
