package dev.orbitvisual.module;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

final class WeatherQuads {
    private WeatherQuads() {}

    static RenderSystem.AutoStorageIndexBuffer prepare(int vertices, boolean indexed) {
        if (!indexed) return null;
        var buffer = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        // Growing the shared index buffer may upload data. Do it before entering the render pass.
        buffer.getBuffer(vertices / 4 * 6);
        return buffer;
    }

    static void draw(RenderPass pass, int vertices, RenderSystem.AutoStorageIndexBuffer indices) {
        if (indices == null) {
            pass.draw(vertices, 1, 0, 0);
        } else {
            pass.setIndexBuffer(indices.getBuffer(), indices.type());
            pass.drawIndexed(vertices / 4 * 6, 1, 0, 0, 0);
        }
    }
}
