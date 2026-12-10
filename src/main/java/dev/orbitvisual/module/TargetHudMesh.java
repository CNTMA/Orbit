package dev.orbitvisual.module;

import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.ByteBuffer;

import static java.lang.Math.*;

/** Builds one camera-relative triangle batch. Scalar positions below are local to the target's interpolated center. */
final class TargetHudMesh {
    static final int STRIDE = 24;
    private static final double TURN = PI * 2;
    private static final int RING_SEGMENTS = 48;
    private static final int TRAIL = 1, HALO = 2, ORB = 3, COMET_HEAD = 5;
    private static final int SOUL_SEGMENTS = 17, SNAKE_SEGMENTS = 36;
    private final ByteBuffer out;
    private final double cx, cy, cz, width, height, unit, radius, time, opacity, squareScale;
    private final Vector3f right, up;
    private final int tint, pale;

    TargetHudMesh(ByteBuffer out, TargetHudModule.Frame frame, CameraRenderState camera) {
        this.out = out;
        cx = frame.center().x - camera.pos.x;
        cy = frame.center().y - camera.pos.y;
        cz = frame.center().z - camera.pos.z;
        width = max(0.15, frame.width());
        height = max(0.20, frame.height());
        unit = max(0.26, min(2.5, max(width, height * 0.58)));
        radius = width * 0.65 + unit * 0.12;
        time = frame.seconds();
        squareScale = frame.squareScale();
        opacity = frame.opacity();
        tint = frame.color();
        pale = mix(tint, 0xffffff, 0.62);
        var inverse = camera.viewRotationMatrix.invert(new Matrix4f());
        right = inverse.transformDirection(1, 0, 0, new Vector3f()).normalize();
        up = inverse.transformDirection(0, 1, 0, new Vector3f()).normalize();
    }

    static int maxVertices(TargetHudModule.Mode mode) {
        return switch (mode) {
            case SOULS -> 3 * (SOUL_SEGMENTS + 1) * 6;
            case INVOKER -> 3 * (24 * 6 + 6);
            case JELLO -> 3 * RING_SEGMENTS * 6;
            case CRYSTALS -> GEM_COUNT * (12 + GEM_SIDES * 4 * 3);
            case SQUARE -> 6;
            case SNAKE -> 2 * (SNAKE_SEGMENTS + 1) * 6;
        };
    }

    void build(TargetHudModule.Mode mode) {
        switch (mode) {
            case SOULS -> souls();
            case INVOKER -> invoker();
            case JELLO -> jello();
            case CRYSTALS -> crystals();
            case SQUARE -> square();
            case SNAKE -> snake();
        }
    }

    private void souls() {
        for (int spirit = 0; spirit < 3; spirit++) {
            double direction = spirit == 1 ? -1 : 1;
            double head = spirit * TURN / 3 + direction * time * (1.72 + spirit * 0.19);
            double yaw = 0.38 + spirit * TURN / 3 + time * (0.14 - spirit * 0.024);
            double orbit = max(width * 0.92, height * 0.56);
            // Each ellipse has its own ascending node; the steep sections hug the sides of the target.
            Point along = new Point(orbit * cos(yaw), 0, orbit * sin(yaw));
            double lean = orbit * (0.38 + 0.075 * spirit);
            Point rise = new Point(-lean * sin(yaw), height * 0.53, lean * cos(yaw));
            trail(head, direction * (1.72 + spirit * 0.055), height * 0.045, along, rise,
                    max(unit * 0.121, height * 0.061), SOUL_SEGMENTS, true);
        }
    }

    private void invoker() {
        for (int i = 0; i < 3; i++) {
            double head = time * 1.66 + i * TURN / 3;
            int color = switch (i) {
                case 0 -> tint;
                case 1 -> mix(tint, 0xffffff, 0.39);
                default -> mix(tint, 0, 0.23);
            };
            for (int j = 0; j < 24; j++) {
                double a = head - (24 - j) * 0.069, b = a + 0.069;
                double strength = (j + 1) / 24.0;
                Point p = orbPosition(i, a), q = orbPosition(i, b);
                double w = unit * (0.004 + 0.015 * strength);
                strip(p, q, p.above(w), q.above(w), color, 0.18 + 0.51 * strength, 0.12 + 0.30 * strength);
            }
            double size = unit * (0.255 + 0.014 * sin(head * 2.0));
            billboard(orbPosition(i, head), size, size, 0, ORB, color, 1);
        }
    }

    private Point orbPosition(int index, double angle) {
        double y = height * (0.23 + 0.23 * sin(angle + index * 0.62));
        return circle(angle, radius * (1.43 + 0.12 * cos(angle * 2 + index)), y);
    }

    private void jello() {
        double phase = time * 2.04;
        double y = height * 0.405 * sin(phase);
        double wake = -height * 0.265 * cos(phase);
        double r = radius * (1.04 + 0.035 * cos(phase * 2));
        ring(r, y, 0.64, r * 1.07, y + wake, 0, tint);
        ring(r * 0.98, y - unit * 0.012, 0.98, r * 1.02, y + unit * 0.013, 0.98, pale);
        ring(r * 1.02, y + unit * 0.009, 0.52, r * 1.13, y, 0, tint);
    }

    private static final int GEM_COUNT = 12, GEM_SIDES = 4;

    private void crystals() {
        double spin = time * 0.53;
        double eyeDistance = max(hypot(cx, cz), unit * 0.45);
        double orbit = max(radius * 1.36, height * 0.49);
        int far = (int) round((atan2(cz, cx) - spin % TURN) * GEM_COUNT / TURN);
        Point[] rim = new Point[GEM_SIDES], table = new Point[GEM_SIDES];
        for (int step = 0; step < GEM_COUNT; step++) {
            // Alternating around the far side draws overlapping stones toward the viewer last.
            int offset = (step & 1) == 0 ? -step / 2 : (step + 1) / 2;
            int i = Math.floorMod(far + offset, GEM_COUNT);
            double a = spin + i * TURN / GEM_COUNT;
            double x = cos(a), z = sin(a);
            double near = -(cx * x + cz * z) / eyeDistance;
            double size = unit * (0.135 + 0.011 * sin(i * 2.37));
            double y = height * (-0.115 - 0.30 * near) + unit * 0.014 * sin(time * 1.7 + i);
            Point p = new Point(orbit * x, max(y, -height * 0.5 + size * 0.81), orbit * z);
            double lean = 0.25 + 0.27 * sin(a * 2.0 + i * 0.81);
            double sl = sin(lean), cl = cos(lean);
            double twist = time * 0.94 + i * 1.92;
            int gemTint = mix(tint, 0xffffff, 0.04 * (i % GEM_SIDES));
            crystalGlow(p, size, mix(gemTint, 0xffffff, 0.12));
            int pigment = crystalPigment(gemTint);
            Point peak = p.offset(x * sl * size * 0.65, cl * size * 0.65, z * sl * size * 0.65);
            Point tip = p.offset(-x * sl * size * 0.77, -cl * size * 0.77, -z * sl * size * 0.77);
            for (int k = 0; k < GEM_SIDES; k++) {
                double b = twist + k * TURN / GEM_SIDES;
                rim[k] = gemPoint(p, x, z, sl, cl, b, size, 0);
                table[k] = gemPoint(p, x, z, sl, cl, b + 0.24, size * 0.41, size * 0.48);
            }
            for (int k = 0; k < GEM_SIDES; k++) {
                int next = (k + 1) % GEM_SIDES;
                int spectral = mix(pigment, gemTint, 0.15 * ((k + i) % GEM_SIDES));
                gemFacet(p, rim[k], rim[next], table[k], spectral, 0.13);
                gemFacet(p, rim[next], table[next], table[k], spectral, 0.46);
                gemFacet(p, table[k], table[next], peak, gemTint, 0.63);
                gemFacet(p, rim[next], rim[k], tip, pigment, -0.07);
            }
        }
    }

    private static int crystalPigment(int color) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        int peak = max(r, max(g, b));
        // Deepen the volume color while keeping the selected hue around the rim.
        r = (int) (0.95 * max(0, peak - 1.65 * (peak - r)));
        g = (int) (0.95 * max(0, peak - 1.65 * (peak - g)));
        b = (int) (0.95 * max(0, peak - 1.65 * (peak - b)));
        return r << 16 | g << 8 | b;
    }

    private void crystalGlow(Point p, double size, int color) {
        double halfWidth = size * 2.93, halfHeight = size * 2.65;
        Point left = p.offset(-right.x * halfWidth, -right.y * halfWidth, -right.z * halfWidth);
        Point rightEdge = p.offset(right.x * halfWidth, right.y * halfWidth, right.z * halfWidth);
        // Taper the lower half all the way to zero before it intersects the plane of the target's feet.
        double clearance = max(0.001, p.y + height * 0.5 - abs(right.y * halfWidth));
        double bottom = min(halfHeight, clearance / max(0.02, up.y));
        Point bl = left.offset(-up.x * bottom, -up.y * bottom, -up.z * bottom);
        Point br = rightEdge.offset(-up.x * bottom, -up.y * bottom, -up.z * bottom);
        Point tl = left.offset(up.x * halfHeight, up.y * halfHeight, up.z * halfHeight);
        Point tr = rightEdge.offset(up.x * halfHeight, up.y * halfHeight, up.z * halfHeight);
        float u0 = HALO * 4 - 1, u1 = HALO * 4 + 1;
        double glow = 0.44;
        vertex(bl, u0, -1, color, glow); vertex(br, u1, -1, color, glow); vertex(left, u0, 0, color, glow);
        vertex(left, u0, 0, color, glow); vertex(br, u1, -1, color, glow); vertex(rightEdge, u1, 0, color, glow);
        vertex(left, u0, 0, color, glow); vertex(rightEdge, u1, 0, color, glow); vertex(tl, u0, 1, color, glow);
        vertex(tl, u0, 1, color, glow); vertex(rightEdge, u1, 0, color, glow); vertex(tr, u1, 1, color, glow);
    }

    private static Point gemPoint(Point center, double x, double z, double sl, double cl,
                                  double angle, double radius, double lift) {
        double radial = cos(angle) * radius;
        double tangent = sin(angle) * radius;
        double out = cl * radial + sl * lift;
        return center.offset(x * out - z * tangent, cl * lift - sl * radial, z * out + x * tangent);
    }

    private void gemFacet(Point center, Point a, Point b, Point c, int color, double polish) {
        double ux = b.x - a.x, uy = b.y - a.y, uz = b.z - a.z;
        double vx = c.x - a.x, vy = c.y - a.y, vz = c.z - a.z;
        double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        double len = sqrt(nx * nx + ny * ny + nz * nz);
        if (nx * (a.x - center.x) + ny * (a.y - center.y) + nz * (a.z - center.z) < 0) len = -len;
        nx /= len; ny /= len; nz /= len;
        if (nx * (cx + a.x) + ny * (cy + a.y) + nz * (cz + a.z) >= 0) return;
        // A broad key and a narrow second reflection leave distinct facets even on a dark background.
        double light = max(0, -nx * 0.58 + ny * 0.65 - nz * 0.49);
        double glint = pow(max(0, nx * 0.47 + ny * 0.44 + nz * 0.76), 9);
        int body = mix(color, 0xffffff, max(0, min(0.98, polish + light * light * 0.70 + glint * 0.62)));
        int edge = mix(body, 0xffffff, 0.035 + light * 0.14);
        triangle(a, b, c, body, edge, body);
    }

    private void square() {
        // The entire camera-facing plane must clear the box, including its vertical extent when looking down.
        var back = right.cross(up, new Vector3f()).normalize();
        double depth = -(cx * back.x + cy * back.y + cz * back.z);
        double boxFront = (width * (abs(back.x) + abs(back.z)) + height * abs(back.y)) * 0.5;
        double modelMargin = min(0.38, 0.10 + width * 0.19 + height * 0.055);
        // Move along the target-to-eye ray so that the reticle stays centered even near a screen edge.
        double front = min(max(0, depth - 0.085), boxFront + modelMargin) / max(0.085, depth);
        // Keep the marker small at arm's length and preserve its apparent size as the plane moves forward.
        double neckSize = max(0.045, min(0.16, min(width * 0.22, height * 0.14)));
        double pulse = 1 + 0.022 * sin(time * 2.48);
        double size = squareScale * 1.65 * min(neckSize, max(0.0, depth) * 0.0375) * (1 - front) * pulse;
        billboard(new Point(-cx * front, -cy * front, -cz * front), size, size, 0.32 * sin(time * 1.55), 0, tint, 0.97);
    }

    private void snake() {
        double orbit = max(width * 0.88, height * 0.47);
        double size = max(unit * 0.143, height * 0.069);
        for (int lane = 0; lane < 2; lane++) {
            double direction = lane == 0 ? 1 : -1;
            double head = lane * 2.48 + direction * time * (1.72 + lane * 0.18);
            double y = height * (lane == 0 ? 0.082 : -0.365) + height * 0.024 * sin(time * 1.2 + lane * 2.7);
            Point along = new Point(orbit, height * 0.035 * direction, 0);
            Point across = new Point(0, height * 0.043, orbit * (1.00 + lane * 0.075));
            trail(head, direction * (4.38 - lane * 0.18), y, along, across, size, SNAKE_SEGMENTS, false);
        }
    }

    /** Sweep two concentric edges. A continuous radial frame avoids a flipping miter at a foreshortened turn. */
    private void trail(double head, double sweep, double y, Point along, Point across, double headSize,
                       int segments, boolean soul) {
        var back = right.cross(up, new Vector3f());
        double centerDepth = max(0.06, -(cx * back.x + (cy + y) * back.y + cz * back.z));
        double centerX = (cx * right.x + (cy + y) * right.y + cz * right.z) / centerDepth;
        double centerY = (cx * up.x + (cy + y) * up.y + cz * up.z) / centerDepth;
        double az = along.dot(back), bz = across.dot(back);
        double ax = along.dot(right) + centerX * az, ay = along.dot(up) + centerY * az;
        double bx = across.dot(right) + centerX * bz, by = across.dot(up) + centerY * bz;
        // On a nearby orbit, perspective advances the parameter much faster on its near side.
        // Reparameterize its projected conic as an ordinary ellipse before calculating the two edges.
        double turn = atan2(bz, az), ct = cos(turn), st = sin(turn);
        double e = min(0.985, hypot(az, bz) / centerDepth), flatten = sqrt(1 - e * e);
        double ux = (ax * ct + bx * st) / (flatten * flatten), uy = (ay * ct + by * st) / (flatten * flatten);
        double vx = (bx * ct - ax * st) / flatten, vy = (by * ct - ay * st) / flatten;
        // The orthogonal part of the projected ellipse basis rotates its cross sections smoothly through both ends.
        double det = ux * vy - uy * vx, winding = det < 0 ? -1 : 1;
        double rotation = atan2(uy - winding * vx, ux + winding * vy);
        double rx = cos(rotation), ry = sin(rotation);
        double major = 0.5 * (hypot(ux + vy, uy - vx) + hypot(ux - vy, uy + vx));
        double minor = abs(det) / max(major, 1.0e-6);
        Point previousLeft = null, previousRight = null;
        float u0 = TRAIL * 4 - 1, u1 = TRAIL * 4 + 1;
        float profile = soul ? 2 : 0;
        for (int j = 0; j <= segments; j++) {
            double life = j / (double) segments;
            double angle = head - sweep * (1 - life);
            double c = cos(angle), s = sin(angle);
            var p = new Point(along.x * c + across.x * s, y + along.y * c + across.y * s, along.z * c + across.z * s);
            double ca = c * ct + s * st, sa = s * ct - c * st;
            double weight = 1.0 / (1.0 - e * ca);
            double pc = (ca - e) * weight, ps = flatten * sa * weight;
            double nx = rx * pc - winding * ry * ps, ny = ry * pc + winding * rx * ps;
            double halfWidth = headSize * (soul ? 0.034 + 0.966 * pow(life, 1.22) : 0.22 + 0.78 * sqrt(life));
            double depth = max(0.06, centerDepth - az * c - bz * s);
            double innerWidth = min(halfWidth, minor * 0.79 * depth / centerDepth);
            double wx = right.x * nx + up.x * ny, wy = right.y * nx + up.y * ny, wz = right.z * nx + up.z * ny;
            Point left = p.offset(-wx * innerWidth, -wy * innerWidth, -wz * innerWidth);
            Point rightEdge = p.offset(wx * halfWidth, wy * halfWidth, wz * halfWidth);
            if (j > 0) {
                float v0 = profile + (j - 1f) / segments, v1 = profile + (float) life;
                vertex(previousLeft, u0, v0, tint, 1); vertex(previousRight, u1, v0, tint, 1); vertex(left, u0, v1, tint, 1);
                vertex(left, u0, v1, tint, 1); vertex(previousRight, u1, v0, tint, 1); vertex(rightEdge, u1, v1, tint, 1);
            }
            previousLeft = left;
            previousRight = rightEdge;
            if (j == segments) {
                // This half-disc starts on the last edge of the strip. Its diameter shares both vertices and UV profile.
                double cap = (halfWidth + innerWidth) * 0.5 * winding * signum(sweep);
                double dx = (-ny * right.x + nx * up.x) * cap, dy = (-ny * right.y + nx * up.y) * cap;
                double dz = (-ny * right.z + nx * up.z) * cap;
                Point tipLeft = left.offset(dx, dy, dz), tipRight = rightEdge.offset(dx, dy, dz);
                float l = COMET_HEAD * 4 - 1, r = COMET_HEAD * 4 + 1;
                vertex(left, l, profile, tint, 1); vertex(rightEdge, r, profile, tint, 1); vertex(tipLeft, l, profile + 1, tint, 1);
                vertex(tipLeft, l, profile + 1, tint, 1); vertex(rightEdge, r, profile, tint, 1); vertex(tipRight, r, profile + 1, tint, 1);
            }
        }
    }

    private record Point(double x, double y, double z) {
        double dot(Vector3f v) { return x * v.x + y * v.y + z * v.z; }
        Point above(double dy) { return new Point(x, y + dy, z); }
        Point offset(double dx, double dy, double dz) { return new Point(x + dx, y + dy, z + dz); }
    }

    private static Point circle(double angle, double radius, double y) {
        return new Point(radius * cos(angle), y, radius * sin(angle));
    }

    private void ring(double r1, double y1, double a1, double r2, double y2, double a2, int color) {
        Point p = circle(0, r1, y1), q = circle(0, r2, y2);
        for (int j = 1; j <= RING_SEGMENTS; j++) {
            double a = j * TURN / RING_SEGMENTS;
            Point p2 = circle(a, r1, y1), q2 = circle(a, r2, y2);
            strip(p, p2, q, q2, color, a1, a2);
            p = p2;
            q = q2;
        }
    }

    private void strip(Point a, Point b, Point c, Point d, int color, double alphaAB, double alphaCD) {
        vertex(a, 0, 0, color, alphaAB); vertex(b, 0, 0, color, alphaAB); vertex(c, 0, 0, color, alphaCD);
        vertex(c, 0, 0, color, alphaCD); vertex(b, 0, 0, color, alphaAB); vertex(d, 0, 0, color, alphaCD);
    }

    private void triangle(Point a, Point b, Point c, int colorA, int colorB, int colorC) {
        vertex(a, 0, 0, colorA, 0.96); vertex(b, 0, 0, colorB, 0.96); vertex(c, 0, 0, colorC, 0.96);
    }

    private void billboard(Point p, double halfWidth, double halfHeight, double roll, int shape, int color, double alpha) {
        double s = sin(roll), c = cos(roll);
        double wx = (c * right.x + s * up.x) * halfWidth, hx = (c * up.x - s * right.x) * halfHeight;
        double wy = (c * right.y + s * up.y) * halfWidth, hy = (c * up.y - s * right.y) * halfHeight;
        double wz = (c * right.z + s * up.z) * halfWidth, hz = (c * up.z - s * right.z) * halfHeight;
        Point bl = p.offset(-wx - hx, -wy - hy, -wz - hz), br = p.offset(wx - hx, wy - hy, wz - hz);
        Point tl = p.offset(-wx + hx, -wy + hy, -wz + hz), tr = p.offset(wx + hx, wy + hy, wz + hz);
        float u0 = shape * 4 - 1, u1 = shape * 4 + 1;
        vertex(bl, u0, -1, color, alpha); vertex(br, u1, -1, color, alpha); vertex(tl, u0, 1, color, alpha);
        vertex(tl, u0, 1, color, alpha); vertex(br, u1, -1, color, alpha); vertex(tr, u1, 1, color, alpha);
    }

    private void vertex(Point p, float u, float v, int color, double alpha) {
        out.putFloat((float) (cx + p.x)).putFloat((float) (cy + p.y)).putFloat((float) (cz + p.z));
        out.putFloat(u).putFloat(v);
        out.put((byte) (color >> 16)).put((byte) (color >> 8)).put((byte) color).put((byte) round(255 * opacity * alpha));
    }

    private static int mix(int first, int second, double amount) {
        double rest = 1 - amount;
        int r = (int) (((first >> 16) & 255) * rest + ((second >> 16) & 255) * amount);
        int g = (int) (((first >> 8) & 255) * rest + ((second >> 8) & 255) * amount);
        int b = (int) ((first & 255) * rest + (second & 255) * amount);
        return (r << 16) | (g << 8) | b;
    }
}
