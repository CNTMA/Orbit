package dev.orbitvisual.gui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.util.Mth;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/** Replays the last extracted ClickGUI frame once, including its original glass backdrop. */
public final class ClickGuiCapture {
    private static final List<GuiElementRenderState> elements = new ArrayList<>();
    private static GuiGraphicsExtractor extracting;
    private static ClickGui owner;
    private static int frameWidth, frameHeight, guiScale;
    private static Frame pending;
    private static GuiRenderer replaying;
    private static RenderTarget output;

    private ClickGuiCapture() {}

    static void beginFrame(ClickGui screen, GuiGraphicsExtractor graphics) {
        var window = Minecraft.getInstance().getWindow();
        owner = screen;
        extracting = graphics;
        frameWidth = window.getWidth();
        frameHeight = window.getHeight();
        guiScale = window.getGuiScale();
        elements.clear();
    }

    static void record(GuiGraphicsExtractor graphics, GuiElementRenderState element) {
        if (graphics == extracting) elements.add(element);
    }

    static void endFrame(GuiGraphicsExtractor graphics) {
        if (extracting == graphics) extracting = null;
    }

    static void discardFrame(ClickGui screen) {
        if (owner == screen) {
            elements.clear();
            extracting = null;
            owner = null;
        }
    }

    public static void request(ClickGui screen) {
        pending = owner == screen && extracting == null && !elements.isEmpty()
                ? new Frame(List.copyOf(elements), frameWidth, frameHeight, guiScale) : null;
    }

    public static void clear() {
        pending = null;
        if (owner != null) discardFrame(owner);
    }

    public static RenderTarget targetFor(GuiRenderer renderer, RenderTarget vanilla) {
        return renderer == replaying ? output : vanilla;
    }

    /** Called inside the first world render following the close. Ownership passes to the caller. */
    public static Snapshot takeSnapshot() {
        Frame frame = pending;
        pending = null;
        if (frame == null) return null;
        var game = Minecraft.getInstance().gameRenderer;
        var window = game.gameRenderState().windowRenderState;
        if (window.width != frame.width || window.height != frame.height || window.guiScale != frame.scale
                || window.width < 1 || window.height < 1) return null;

        var state = new GuiRenderState();
        int x0 = window.width, y0 = window.height, x1 = 0, y1 = 0;
        for (var element : frame.elements) {
            var box = element.bounds();
            x0 = Math.min(x0, box.left() * frame.scale);
            y0 = Math.min(y0, box.top() * frame.scale);
            x1 = Math.max(x1, box.right() * frame.scale);
            y1 = Math.max(y1, box.bottom() * frame.scale);
            state.addGuiElement(element);
        }
        float left = Mth.clamp((float) x0 / frame.width, 0, 1);
        float top = Mth.clamp((float) y0 / frame.height, 0, 1);
        float right = Mth.clamp((float) x1 / frame.width, 0, 1);
        float bottom = Mth.clamp((float) y1 / frame.height, 0, 1);
        if (left >= right || top >= bottom) return null;

        var target = new TextureTarget("Orbit frozen ClickGUI", frame.width, frame.height, GpuFormat.RGBA8_UNORM, null);
        var projection = RenderSystem.getProjectionMatrixBuffer();
        var type = RenderSystem.getProjectionType();
        boolean rendered = false;
        try (var renderer = new GuiRenderer(state, game.featureRenderDispatcher(), List.of())) {
            RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(), new Vector4f(0, 0, 0, 0));
            replaying = renderer;
            output = target;
            renderer.render();
            renderer.endFrame();
            rendered = true;
        } finally {
            replaying = null;
            output = null;
            RenderSystem.setProjectionMatrix(projection, type);
            if (!rendered) target.destroyBuffers();
        }
        return new Snapshot(target, left, top, right, bottom);
    }

    private record Frame(List<GuiElementRenderState> elements, int width, int height, int scale) {}

    /** Rectangle is normalized from the top left. UVs address a native render target. */
    public record Snapshot(TextureTarget target, float left, float top, float right, float bottom)
            implements AutoCloseable {
        public GpuTextureView view() { return target.getColorTextureView(); }
        public float u0() { return left; }
        public float v0() { return 1 - top; }
        public float u1() { return right; }
        public float v1() { return 1 - bottom; }

        @Override public void close() { target.destroyBuffers(); }
    }
}
