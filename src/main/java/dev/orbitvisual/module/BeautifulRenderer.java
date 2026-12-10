package dev.orbitvisual.module;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import java.util.Optional;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class BeautifulRenderer {
    private static final String PARAMS = "BeautifulLight";
    private static final RenderPipeline LIGHT = pipeline("beautiful_volume", false), COMPOSITE = pipeline("beautiful_composite", true);
    private static final Matrix4f INVERSE = new Matrix4f();
    private static final Vector3f SUN = new Vector3f(), TINT = new Vector3f();
    private static final Vector4f SUN_CLIP = new Vector4f();
    private static TextureTarget scattering, scene;
    private static BeautifulLightVolume volume;

    private BeautifulRenderer() {}
    public static void initialize() { /* Register both pipelines before resource loading. */ }

    private static RenderPipeline pipeline(String name, boolean composite) {
        var resources = BindGroupLayout.builder().withUniform(PARAMS, UniformType.UNIFORM_BUFFER);
        if (composite) resources.withUniform("LightVolume", UniformType.COMBINED_IMAGE_SAMPLER);
        return RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
                .withLocation(OrbitVisual.id("pipeline/" + name))
                .withVertexShader("core/screenquad").withFragmentShader(OrbitVisual.id("core/" + name))
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
                .withBindGroupLayout(resources.build())
                .withColorTargetState(ColorTargetState.DEFAULT).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                .withCull(false).build());
    }

    public static void render(RenderTarget target, LevelRenderState world, ClientLevel level) {
        var m = OrbitVisual.beautiful();
        if (m == null || !m.enabled() || (!m.usesVolume() && m.bloom() == 0 && m.grade() == 0)) {
            if (scene != null) close();
            return;
        }
        var camera = world.cameraRenderState;
        var depth = target.getDepthTextureView();
        if (!camera.initialized || depth == null || target.getColorTextureView() == null
                || camera.entityRenderState.doesMobEffectBlockSky || camera.fogType == FogType.LAVA
                || camera.fogType == FogType.POWDER_SNOW) return;
        var lightPipeline = RenderSystem.getCompiledPipelineNullable(LIGHT);
        var compositePipeline = RenderSystem.getCompiledPipelineNullable(COMPOSITE);
        if (lightPipeline == null || compositePipeline == null) return;
        var sky = world.skyRenderState;
        boolean outside = sky.skybox == DimensionType.Skybox.OVERWORLD;
        float elevation = Mth.cos(sky.sunAngle);
        boolean moon = elevation < -.035f;
        float angle = moon ? sky.moonAngle : sky.sunAngle;
        SUN.set(-Mth.sin(angle), Mth.cos(angle), 0);
        float warmth = 1 - Mth.clamp(Math.max(elevation, 0) * 2.4f, 0, 1);
        if (moon) TINT.set(.38f, .56f, 1f);
        else TINT.set(1f, .93f - .31f * warmth, .77f - .47f * warmth);
        float intensity = moon ? .20f : .65f + .35f * Mth.clamp(elevation * 3, 0f, 1f);
        if (ShaderSkyRenderer.active(world)) intensity = ShaderSkyRenderer.reflectedLighting(TINT, SUN, intensity);
        intensity *= outside ? sky.rainBrightness * Mth.clamp((SUN.y + .08f) * 9f, 0, 1) : 0f;
        if (camera.fogType == FogType.WATER) intensity *= .28f;

        if (m.usesVolume()) {
            if (volume == null) volume = new BeautifulLightVolume();
            volume.update(level, camera.pos, world.gameTime, SUN);
        } else if (volume != null) {
            volume.close();
            volume = null;
        }
        boolean valid = volume != null && volume.ready;
        SUN_CLIP.set(SUN, 0).mul(camera.viewRotationMatrix).mul(camera.projectionMatrix);
        float inverseW = SUN_CLIP.w > .05f ? .5f / SUN_CLIP.w : 0f;
        int divisor = OrbitVisual.fastGraphics() ? 4 : 2;
        int width = Math.max(1, (target.width + divisor - 1) / divisor);
        int height = Math.max(1, (target.height + divisor - 1) / divisor);
        var format = target.getColorTexture().getFormat();
        if (scene == null || scene.getColorTexture().getFormat() != format) {
            if (scene != null) scene.destroyBuffers();
            scene = new TextureTarget("Orbit Beautiful scene", target.width, target.height, format, null);
        } else if (scene.width != target.width || scene.height != target.height) scene.resize(target.width, target.height);
        if (scattering == null) scattering = new TextureTarget("Orbit Beautiful radiance", width, height, GpuFormat.RGBA8_UNORM, null);
        else if (scattering.width != width || scattering.height != height) scattering.resize(width, height);

        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        GpuBufferSlice uniforms;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(160, device.getDeviceInfo().limits().minUniformOffsetAlignment(), GpuBuffer.USAGE_UNIFORM)) {
            Std140Builder.intoBuffer(mapped.data())
                    .putMat4f(INVERSE.set(camera.projectionMatrix).mul(camera.viewRotationMatrix).invert())
                    .putVec4(valid ? (float)(camera.pos.x - volume.originX) : 0f,
                            valid ? (float)(camera.pos.y - volume.originY) : 0f,
                            valid ? (float)(camera.pos.z - volume.originZ) : 0f, valid ? 1f : 0f)
                    .putVec4(SUN.x, SUN.y, SUN.z, intensity)
                    .putVec4(TINT.x, TINT.y, TINT.z, m.grade())
                    .putVec4(m.rays(), m.lamps(), m.haze(), m.bloom())
                    .putVec4(BeautifulLightVolume.WIDTH, BeautifulLightVolume.HEIGHT, divisor == 4 ? 12 : 22, moon ? 1f : 0f)
                    .putVec4(.5f + SUN_CLIP.x * inverseW, .5f + SUN_CLIP.y * inverseW, inverseW > 0 ? 1f : 0f, 0f);
            uniforms = mapped.slice();
        }
        var linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        var color = target.getColorTextureView();
        try (var pass = encoder.createRenderPass(() -> "Orbit light scattering and bloom", scattering.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(lightPipeline);
            pass.setUniform("Sampler0", color, linear);
            pass.setUniform("Sampler1", depth, nearest);
            pass.setUniform("Sampler2", valid ? volume.texture.getTextureView() : color, linear);
            pass.setUniform(PARAMS, uniforms);
            pass.draw(3, 1, 0, 0);
        }
        try (var pass = encoder.createRenderPass(() -> "Orbit Beautiful composite", scene.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(compositePipeline);
            pass.setUniform("Sampler0", color, nearest);
            pass.setUniform("Sampler1", depth, nearest);
            pass.setUniform("Sampler2", scattering.getColorTextureView(), nearest);
            pass.setUniform("LightVolume", valid ? volume.texture.getTextureView() : color, linear);
            pass.setUniform(PARAMS, uniforms);
            pass.draw(3, 1, 0, 0);
        }
        encoder.copyTextureToTexture(scene.getColorTexture(), target.getColorTexture(), 0, 0, 0, 0, 0, target.width, target.height);
    }

    public static void close() {
        if (volume != null) volume.close();
        if (scene != null) scene.destroyBuffers();
        if (scattering != null) scattering.destroyBuffers();
        volume = null;
        scene = scattering = null;
    }
}
