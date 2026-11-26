package com.orbitdlc.client.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.orbitdlc.OrbitDLC;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;

final class CosmeticMesh {
    private static final Map<String, CosmeticMesh> CACHE = new HashMap<>();
    private static final CosmeticMesh EMPTY = new CosmeticMesh(new float[0]);
    static final int STRIDE = 8;
    final float[] vertices;

    private CosmeticMesh(float[] vertices) {
        this.vertices = vertices;
    }

    static CosmeticMesh get(String id) {
        return CACHE.computeIfAbsent(id, CosmeticMesh::read);
    }

    private static CosmeticMesh read(String id) {
        try (var stream = CosmeticMesh.class.getResourceAsStream("/assets/orbitdlc/cosmetic_meshes/" + id + ".mesh")) {
            if (stream == null) return EMPTY;
            var bytes = ByteBuffer.wrap(stream.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            if (bytes.remaining() < 16) return EMPTY;
            int count = bytes.getInt();
            if (count <= 0 || count % (STRIDE * 4) != 0 || (long) count * Float.BYTES != bytes.capacity() - 16) return EMPTY;
            bytes.position(16);
            float[] data = new float[count];
            bytes.asFloatBuffer().get(data);
            return new CosmeticMesh(data);
        } catch (IOException error) {
            OrbitDLC.LOGGER.warn("Could not load cosmetic mesh {}", id, error);
            return EMPTY;
        }
    }

    void submit(PoseStack pose, SubmitNodeCollector collector, Identifier texture, int light) {
        if (vertices.length == 0) return;
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture), (captured, out) -> {
            for (int i = 0; i < vertices.length; i += STRIDE) {
                out.addVertex(captured, vertices[i] / 16f, vertices[i + 1] / 16f, vertices[i + 2] / 16f)
                        .setColor(-1).setUv(vertices[i + 3], vertices[i + 4])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                        .setNormal(captured, vertices[i + 5], vertices[i + 6], vertices[i + 7]);
            }
        });
    }
}