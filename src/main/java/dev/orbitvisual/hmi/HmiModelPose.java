package dev.orbitvisual.hmi;

import java.util.ArrayList;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** Per-baked-quad transforms produced by the original item_model script. */
public final class HmiModelPose {
    private final ArrayList<Matrix4f> matrices = new ArrayList<>();

    void add(int first, int last, Matrix4fc operation) {
        while (matrices.size() <= last) matrices.add(null);
        for (int i = first; i <= last; i++) {
            var old = matrices.get(i);
            if (old == null) matrices.set(i, new Matrix4f(operation));
            else operation.mul(old, old);
        }
    }

    public Matrix4fc matrix(int quadIndex) {
        return quadIndex >= 0 && quadIndex < matrices.size() ? matrices.get(quadIndex) : null;
    }

    void append(HmiModelPose overlay) {
        var merged = new ArrayList<>(overlay.matrices);
        for (int i = 0; i < merged.size(); i++) {
            var change = merged.get(i);
            if (change == null) continue;
            var previous = matrix(i);
            var next = previous == null ? change : change.mul(previous, new Matrix4f());
            if (!next.isFinite()) throw new IllegalArgumentException("Invalid local HMI model transform");
            merged.set(i, next);
        }
        while (matrices.size() < merged.size()) matrices.add(null);
        for (int i = 0; i < merged.size(); i++) if (merged.get(i) != null) matrices.set(i, merged.get(i));
    }
}
