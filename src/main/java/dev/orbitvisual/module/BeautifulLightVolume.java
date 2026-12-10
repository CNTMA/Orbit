package dev.orbitvisual.module;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** A camera-local volume of directional transmission, sky exposure and emitted block light. */
final class BeautifulLightVolume implements AutoCloseable {
    static final int WIDTH = 40, HEIGHT = 28;
    private static final int PLANE = WIDTH * WIDTH, COUNT = PLANE * HEIGHT;
    final DynamicTexture texture = new DynamicTexture("Orbit light volume", WIDTH, WIDTH * HEIGHT, true);
    private final float[] transmission = new float[COUNT], sunlight = new float[COUNT];
    private final byte[] sky = new byte[COUNT], lamps = new byte[COUNT];
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private int scanX, scanY, scanZ, row;
    int originX, originY, originZ;
    private long lastTick = Long.MIN_VALUE;
    boolean ready;

    void update(ClientLevel level, Vec3 eye, long tick, Vector3f sun) {
        int x = Mth.floor(eye.x) - WIDTH / 2, y = Mth.floor(eye.y) - HEIGHT / 2, z = Mth.floor(eye.z) - WIDTH / 2;
        if (ready && (Math.abs(originX - x) >= WIDTH / 2 || Math.abs(originZ - z) >= WIDTH / 2
                || Math.abs(originY - y) >= HEIGHT / 2)) ready = false;
        if (lastTick == tick) return;
        lastTick = tick;
        if (row == 0 || Math.abs(x - scanX) > WIDTH / 2 || Math.abs(z - scanZ) > WIDTH / 2
                || Math.abs(y - scanY) > HEIGHT / 2) {
            scanX = x;
            scanY = y;
            scanZ = z;
            row = 0;
        }
        // Read a few layers per tick. No chunk loads or world writes are needed.
        int end = Math.min(row + 5, HEIGHT);
        var skylight = level.getLightEngine().getLayerListener(LightLayer.SKY);
        var blocklight = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
        for (int dz = 0; dz < WIDTH; dz++) {
            for (int dx = 0; dx < WIDTH; dx++) {
                int wx = scanX + dx, wz = scanZ + dz;
                var chunk = level.getChunkSource().getChunkNow(wx >> 4, wz >> 4);
                for (int dy = row; dy < end; dy++) {
                    int i = dx + dz * WIDTH + dy * PLANE;
                    pos.set(wx, scanY + dy, wz);
                    if (chunk == null) {
                        transmission[i] = 0;
                        sky[i] = lamps[i] = 0;
                        continue;
                    }
                    var state = chunk.getBlockState(pos);
                    int damp = state.getLightDampening();
                    transmission[i] = state.isAir() ? 1f : state.isSolidRender() ? 0f
                            : state.is(BlockTags.LEAVES) ? .47f : damp >= 15 ? .22f : 1f - .09f * damp;
                    sky[i] = (byte) skylight.getLightValue(pos);
                    lamps[i] = (byte) Math.max(blocklight.getLightValue(pos), state.getLightEmission());
                }
            }
        }
        row = end;
        if (row == HEIGHT) {
            illuminate(sun);
            originX = scanX;
            originY = scanY;
            originZ = scanZ;
            row = 0;
            ready = true;
        }
    }

    private void illuminate(Vector3f sun) {
        // Sweep from the light toward the scene. Each voxel interpolates the four upstream
        // neighbours on the dominant-axis plane, then attenuates the light through its material.
        float ax = Math.abs(sun.x), ay = Math.abs(sun.y), az = Math.abs(sun.z);
        int sx = sun.x < 0 ? -1 : 1, sy = sun.y < 0 ? -1 : 1, sz = sun.z < 0 ? -1 : 1;
        int primary, sideA, sideB;
        float a, b;
        if (ax >= ay && ax >= az) {
            primary = sx; sideA = sy * PLANE; sideB = sz * WIDTH; a = ay / ax; b = az / ax;
        } else if (ay >= az) {
            primary = sy * PLANE; sideA = sx; sideB = sz * WIDTH; a = ax / ay; b = az / ay;
        } else {
            primary = sz * WIDTH; sideA = sx; sideB = sy * PLANE; a = ax / az; b = ay / az;
        }
        // With an exactly horizontal ray, a zero-weight neighbour could otherwise point outside the array.
        if (a == 0f) sideA = 0;
        if (b == 0f) sideB = 0;
        int x0 = sx > 0 ? WIDTH - 1 : 0, z0 = sz > 0 ? WIDTH - 1 : 0, y0 = sy > 0 ? HEIGHT - 1 : 0;
        var pixels = texture.getPixels();
        for (int y = y0; y >= 0 && y < HEIGHT; y -= sy) {
            for (int z = z0; z >= 0 && z < WIDTH; z -= sz) {
                for (int x = x0; x >= 0 && x < WIDTH; x -= sx) {
                    int i = x + WIDTH * z + PLANE * y;
                    float direct;
                    if ((x == x0 && ax > 0) || (y == y0 && ay > 0) || (z == z0 && az > 0)) {
                        float open = sky[i] / 15f;
                        direct = open * open * open;
                    } else {
                        int j = i + primary;
                        direct = Mth.lerp(b, Mth.lerp(a, sunlight[j], sunlight[j + sideA]),
                                Mth.lerp(a, sunlight[j + sideB], sunlight[j + sideB + sideA]));
                    }
                    sunlight[i] = direct * transmission[i];
                    pixels.setPixelABGR(x, z + WIDTH * y, 0xff000000 | (lamps[i] * 17 << 16)
                            | (sky[i] * 17 << 8) | Math.round(255 * sunlight[i]));
                }
            }
        }
        texture.upload();
    }

    @Override public void close() { texture.close(); }
}
