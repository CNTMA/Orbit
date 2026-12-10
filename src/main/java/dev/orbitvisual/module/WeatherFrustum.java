package dev.orbitvisual.module;

import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

/** Clip a camera-relative column against the four sides of the actual projection. */
final class WeatherFrustum {
    private final Vector4f[] sides = {new Vector4f(), new Vector4f(), new Vector4f(), new Vector4f()};
    float low, high;

    WeatherFrustum(CameraRenderState camera) {
        Matrix4f clip = new Matrix4f(camera.projectionMatrix).mul(camera.viewRotationMatrix);
        for (int i = 0; i < sides.length; i++) clip.frustumPlane(Matrix4fc.PLANE_NX + i, sides[i]);
    }

    boolean clip(float x, float z, float halfX, float halfZ, float lowY, float highY) {
        low = lowY;
        high = highY;
        for (Vector4f side : sides) {
            float edge = side.x * x + side.z * z + side.w + Math.abs(side.x) * halfX + Math.abs(side.z) * halfZ;
            if (edge + Math.max(side.y * low, side.y * high) < 0) return false;
            if (side.y > 0.00001f) low = Math.max(low, -edge / side.y);
            if (side.y < -0.00001f) high = Math.min(high, -edge / side.y);
        }
        return true;
    }
}
