package dev.orbitvisual.gui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

import java.util.Optional;

public final class GlassBackdrop {
    public static final Identifier WORLD_TEXTURE = OrbitVisual.id("dynamic/world_glass");
    private static TextureTarget horizontal;
    private static TextureTarget blurred;
    private static TextureSetup texture;
    private static boolean quarterSize;
    private static boolean worldTextureRegistered;

    private GlassBackdrop() {}

    static TextureSetup prepare(int width, int height) {
        boolean compact = OrbitVisual.fastGraphics();
        int divisor = compact ? 4 : 2;
        int w = Math.max(1, width / divisor);
        int h = Math.max(1, height / divisor);
        if (blurred == null || blurred.width != w || blurred.height != h || quarterSize != compact) {
            close();
            quarterSize = compact;
            horizontal = new TextureTarget("Orbit glass horizontal blur", w, h, GpuFormat.RGBA8_UNORM, null);
            blurred = new TextureTarget("Orbit glass vertical blur", w, h, GpuFormat.RGBA8_UNORM, null);
            texture = TextureSetup.singleTexture(blurred.getColorTextureView(), OrbitGraphics.linearSampler());
        }
        return texture;
    }

    public static void capture(RenderTarget world) {
        if (blurred == null || world.getColorTextureView() == null) return;
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        blur(encoder, OrbitGraphics.BLUR_X, world.getColorTextureView(), horizontal);
        blur(encoder, quarterSize ? OrbitGraphics.BLUR_Y_COMPACT : OrbitGraphics.BLUR_Y, horizontal.getColorTextureView(), blurred);
    }

    /** RenderType materials look up their samplers by identifier. The blur targets retain ownership. */
    public static void captureForWorldMaterial(RenderTarget world) {
        var client = Minecraft.getInstance();
        var window = client.getWindow();
        // The extracted HUD may already reference this frame's view, even with a scaled world target.
        prepare(window.getWidth(), window.getHeight());
        if (!worldTextureRegistered) {
            client.getTextureManager().register(WORLD_TEXTURE, new AbstractTexture() {
                { sampler = OrbitGraphics.linearSampler(); }
                @Override public GpuTexture getTexture() { return blurred.getColorTexture(); }
                @Override public GpuTextureView getTextureView() { return blurred.getColorTextureView(); }
            });
            worldTextureRegistered = true;
        }
        capture(world);
    }

    private static void blur(CommandEncoder encoder, RenderPipeline pipeline, GpuTextureView input, TextureTarget output) {
        try (var pass = encoder.createRenderPass(() -> "Orbit glass blur", output.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            pass.setUniform("Sampler0", input, OrbitGraphics.linearSampler());
            pass.draw(3, 1, 0, 0);
        }
    }

    public static void close() {
        if (worldTextureRegistered) {
            Minecraft.getInstance().getTextureManager().release(WORLD_TEXTURE);
            worldTextureRegistered = false;
        }
        if (horizontal != null) horizontal.destroyBuffers();
        if (blurred != null) blurred.destroyBuffers();
        horizontal = null;
        blurred = null;
        texture = null;
    }
}
