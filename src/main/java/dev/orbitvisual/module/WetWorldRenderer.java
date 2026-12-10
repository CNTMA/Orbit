package dev.orbitvisual.module;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import dev.orbitvisual.module.WetWorldModule.Slider;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.Fluids;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class WetWorldRenderer {
    private static final String UNIFORM = "WetSurface";
    private static final String WAVE_UNIFORM = "JumpSurface";
    private static final int ATLAS_BINS = 32, GLASS_SLOTS = 36;
    private static final int BUFFER_BYTES = 800 + ATLAS_BINS * 16;
    private static final Vector4f[] MATERIALS = new Vector4f[GLASS_SLOTS + 6];
    private static final ByteBuffer GLASS_INDEX = ByteBuffer.allocateDirect((GLASS_SLOTS + ATLAS_BINS) * 16).order(ByteOrder.nativeOrder());
    private static final ByteBuffer FLUID_RECTS = ByteBuffer.allocateDirect(6 * 16).order(ByteOrder.nativeOrder());
    private static TextureAtlasSprite atlasGeneration;
    private static FluidModel waterGeneration, lavaGeneration;
    private static final BindGroupLayout LAYOUT = BindGroupLayout.builder().withUniform(UNIFORM, UniformType.UNIFORM_BUFFER).build();
    private static final BindGroupLayout WAVE_LAYOUT = BindGroupLayout.builder().withUniform(WAVE_UNIFORM, UniformType.UNIFORM_BUFFER).build();
    private static final BindGroupLayout COMBINED_LAYOUT = BindGroupLayout.builder().withUniform(UNIFORM, UniformType.UNIFORM_BUFFER)
            .withUniform(WAVE_UNIFORM, UniformType.UNIFORM_BUFFER).build();
    private static final Map<RenderPipeline, RenderPipeline> VARIANTS = new IdentityHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> WAVE_VARIANTS = new IdentityHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> COMBINED_VARIANTS = new IdentityHashMap<>();
    private static final RenderStateDataKey<Float> RAIN = RenderStateDataKey.create(() -> "Orbit surface rain");
    private static final RenderStateDataKey<WaveFrame> WAVES = RenderStateDataKey.create(() -> "Orbit jump waves");
    private static GpuBufferSlice currentFrame;
    private static GpuBufferSlice waveFrame;
    private static long lastFrame;
    private static double rippleTime, frostTime;

    private WetWorldRenderer() {}

    private record WaveFrame(List<JumCirclesModule.Wave> waves, float width, float relief, float glow, int rings, int tint) {}

    public static void initialize() {
        register("wet_terrain", RenderPipelines.SOLID_TERRAIN, RenderPipelines.SOLID_TERRAIN_MULTIDRAW,
                RenderPipelines.CUTOUT_TERRAIN, RenderPipelines.CUTOUT_TERRAIN_MULTIDRAW,
                RenderPipelines.TRANSLUCENT_TERRAIN, RenderPipelines.TRANSLUCENT_TERRAIN_MULTIDRAW,
                RenderPipelines.OIT_TERRAIN.accumulatePipeline(), RenderPipelines.OIT_TERRAIN_MULTIDRAW.accumulatePipeline());
        register("wet_entity", RenderPipelines.ENTITY_SOLID, RenderPipelines.ENTITY_SOLID_Z_OFFSET_FORWARD,
                RenderPipelines.ENTITY_CUTOUT, RenderPipelines.ENTITY_CUTOUT_CULL, RenderPipelines.ENTITY_CUTOUT_Z_OFFSET,
                RenderPipelines.ENTITY_TRANSLUCENT, RenderPipelines.ENTITY_TRANSLUCENT_CULL,
                RenderPipelines.OIT_ENTITY.accumulatePipeline(), RenderPipelines.OIT_ENTITY_CULL.accumulatePipeline());
        register("wet_moving_block", RenderPipelines.SOLID_BLOCK, RenderPipelines.CUTOUT_BLOCK,
                RenderPipelines.TRANSLUCENT_BLOCK, RenderPipelines.OIT_TRANSLUCENT_BLOCK.accumulatePipeline());
        LevelExtractionEvents.END_EXTRACTION.register(context -> {
            var state = context.levelState();
            if (OrbitVisual.wetWorld().enabled() || OrbitVisual.snow().enabled()) {
                state.setData(RAIN, context.level().canHaveWeather() ? context.level().getRainLevel(state.worldPartialTicks) : 0f);
            } else {
                state.setData(RAIN, null);
            }
            var jump = OrbitVisual.jumCircles();
            var waves = jump.enabled() ? jump.waves(state.worldPartialTicks) : List.<JumCirclesModule.Wave>of();
            state.setData(WAVES, waves.isEmpty() ? null : new WaveFrame(waves, jump.width(), jump.relief(),
                    jump.glow(), jump.rings(), jump.renderedColor()));
        });
    }

    private static void register(String shader, RenderPipeline... originals) {
        for (RenderPipeline original : originals) {
            var targets = original.getColorTargetStates().toArray(ColorTargetState[]::new);
            var nativeState = new RenderPipeline.Snippet(original.getShaders(), Optional.of(original.getShaderDefines()),
                    Optional.of(original.getBindGroupLayouts()), targets, targets.length,
                    Optional.ofNullable(original.getDepthStencilState()), Optional.of(original.getPolygonMode()),
                    Optional.of(original.isCull()), original.getVertexFormatBindings().toArray(VertexFormat[]::new),
                    Optional.of(original.getPrimitiveTopology()), original.pushConstantSize());
            VARIANTS.put(original, variant(original, nativeState, shader, "wet", LAYOUT));
            if (shader.equals("wet_terrain")) {
                WAVE_VARIANTS.put(original, variant(original, nativeState, shader, "jump", WAVE_LAYOUT, "JUMP_WAVES", "JUMP_ONLY"));
                COMBINED_VARIANTS.put(original, variant(original, nativeState, shader, "wet_jump", COMBINED_LAYOUT, "JUMP_WAVES"));
            }
        }
    }

    private static RenderPipeline variant(RenderPipeline original, RenderPipeline.Snippet nativeState, String shader,
                                          String path, BindGroupLayout layout, String... defines) {
        var program = OrbitVisual.id("core/" + shader);
        var builder = RenderPipeline.builder(nativeState)
                .withLocation(OrbitVisual.id(path + "/" + original.getLocation().getPath()))
                .withVertexShader(program).withFragmentShader(program).withBindGroupLayout(layout);
        for (String define : defines) builder.withShaderDefine(define);
        return RenderPipelinesAccess.orbitvisual$register(builder.build());
    }

    public static void beginFrame(LevelRenderState state) {
        currentFrame = null;
        var waves = state.getData(WAVES);
        waveFrame = state.cameraRenderState.initialized && waves != null ? uploadWaves(state, waves) : null;
        var module = OrbitVisual.wetWorld();
        var snow = OrbitVisual.snow();
        if (module == null || snow == null || !module.enabled() && !snow.enabled()) return;
        Float rain = state.getData(RAIN);
        float amount = module.enabled() ? portion(module, Slider.WETNESS) : 0;
        float coverage = snow.enabled() ? snow.value(SnowModule.Slider.COVERAGE) * 0.01f : 0;
        if (rain == null || !state.cameraRenderState.initialized) return;
        if (module.onlyRain()) amount *= rain;
        if (amount <= 0 && coverage <= 0) return;
        long now = System.nanoTime();
        double delta = (now - lastFrame) * 1.0e-9;
        if (lastFrame != 0 && delta < 0.5) {
            if (amount > 0 && module.ripples()) rippleTime += delta * portion(module, Slider.RIPPLE_SPEED);
            if (coverage > 0) frostTime += delta;
        }
        lastFrame = now;
        var sky = state.skyRenderState;
        boolean outdoorSky = sky.skybox == DimensionType.Skybox.OVERWORLD;
        var skyLight = sky.skyColor == null ? new Vector3f(0.18f, 0.17f, 0.24f) : new Vector3f(sky.skyColor);
        var sun = new Vector3f(-Mth.sin(sky.sunAngle), Mth.cos(sky.sunAngle), 0);
        float brightness = outdoorSky ? Mth.clamp(0.12f + Math.max(0, sun.y) * 0.88f, 0, 1) : 0;
        if (sun.y < 0) sun.set(-Mth.sin(sky.moonAngle), Mth.cos(sky.moonAngle), 0);
        if (outdoorSky && ShaderSkyRenderer.active(state)) {
            brightness = ShaderSkyRenderer.reflectedLighting(skyLight, sun, brightness);
        }
        var device = RenderSystem.getDevice();
        var memory = device.createCommandEncoder().transientMemory();
        int alignment = device.getDeviceInfo().limits().minUniformOffsetAlignment();
        try (var mapped = memory.allocateGpuMapped(BUFFER_BYTES, alignment, GpuBuffer.USAGE_UNIFORM)) {
            var raw = mapped.data();
            var data = Std140Builder.intoBuffer(raw)
                    .putVec4(amount, portion(module, Slider.DARKENING), portion(module, Slider.REFLECTION), portion(module, Slider.ROUGHNESS))
                    .putVec4(portion(module, Slider.PUDDLES), (float) rippleTime, module.ripples() ? 1 : 0, rain)
                    .putVec4(sun.x, sun.y, sun.z, brightness * (1 - 0.64f * rain))
                    .putVec4(skyLight.x, skyLight.y, skyLight.z, outdoorSky ? 1 : 0);
            var fluids = Minecraft.getInstance().getModelManager().getFluidStateModelSet();
            FluidModel water = fluids.get(Fluids.WATER.defaultFluidState()), lava = fluids.get(Fluids.LAVA.defaultFluidState());
            TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
            if (atlasGeneration != atlas.missingSprite() || water != waterGeneration || lava != lavaGeneration) {
                updateMaterialIndex(atlas, water, lava);
            }
            copy(raw, FLUID_RECTS);
            var eye = state.cameraRenderState.pos;
            data.putVec4(tile(eye.x), tile(eye.y), tile(eye.z), 0);
            data.putVec4(coverage, snow.value(SnowModule.Slider.DENSITY) * 0.01f, snow.value(SnowModule.Slider.SIZE) * 0.01f,
                    snow.value(SnowModule.Slider.SPARKLE) * 0.01f)
                    .putVec4(snow.value(SnowModule.Slider.SIDE_COVERAGE) * 0.01f, coverage > 0 ? 1 : 0, (float) frostTime,
                            OrbitVisual.fastGraphics() ? 1 : 0);
            int tint = snow.renderedColor();
            data.putVec4((tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f, 0);
            copy(raw, GLASS_INDEX);
            currentFrame = mapped.slice();
        }
    }

    private static GpuBufferSlice uploadWaves(LevelRenderState state, WaveFrame frame) {
        var eye = state.cameraRenderState.pos;
        var device = RenderSystem.getDevice();
        int alignment = device.getDeviceInfo().limits().minUniformOffsetAlignment();
        int capacity = JumCirclesModule.MAX_WAVES;
        int count = Math.min(capacity, frame.waves.size());
        var memory = device.createCommandEncoder().transientMemory();
        try (var mapped = memory.allocateGpuMapped((capacity + 3) * 16, alignment, GpuBuffer.USAGE_UNIFORM)) {
            var data = Std140Builder.intoBuffer(mapped.data());
            for (int i = 0; i < capacity; i++) {
                if (i < count) {
                    var wave = frame.waves.get(i);
                    var origin = wave.origin();
                    data.putVec4((float) (origin.x - eye.x), (float) (origin.y - eye.y),
                            (float) (origin.z - eye.z), wave.radius());
                } else {
                    data.putVec4(0, 0, 0, 0);
                }
            }
            for (int i = 0; i < capacity; i++) data.putFloat(i < count ? frame.waves.get(i).opacity() : 0f);
            data.putVec4(frame.width, frame.relief, frame.glow, count);
            data.putVec4((frame.tint >> 16 & 255) / 255f, (frame.tint >> 8 & 255) / 255f,
                    (frame.tint & 255) / 255f, frame.rings);
            return mapped.slice();
        }
    }

    private static void copy(ByteBuffer target, ByteBuffer cached) {
        int pos = target.position();
        target.put(pos, cached, 0, cached.capacity()).position(pos + cached.capacity());
    }

    private static void updateMaterialIndex(TextureAtlas atlas, FluidModel water, FluidModel lava) {
        atlasGeneration = atlas.missingSprite();
        waterGeneration = water;
        lavaGeneration = lava;
        int i = 0;
        MATERIALS[i++] = glass(atlas, "glass");
        MATERIALS[i++] = glass(atlas, "glass_pane_top");
        MATERIALS[i++] = glass(atlas, "tinted_glass");
        for (var dye : DyeColor.values()) {
            String name = dye.getName() + "_stained_glass";
            MATERIALS[i++] = glass(atlas, name);
            MATERIALS[i++] = glass(atlas, name + "_pane_top");
        }
        MATERIALS[i] = new Vector4f(-1);
        fluid(GLASS_SLOTS, water);
        fluid(GLASS_SLOTS + 3, lava);
        int[][] bins = new int[ATLAS_BINS][4];
        GLASS_INDEX.clear();
        FLUID_RECTS.clear();
        for (int id = 0; id < MATERIALS.length; id++) {
            Vector4f b = MATERIALS[id];
            ByteBuffer out = id < GLASS_SLOTS ? GLASS_INDEX : FLUID_RECTS;
            out.putFloat(b.x).putFloat(b.y).putFloat(b.z).putFloat(b.w);
            if (b.x < 0) continue;
            int word = id / 32, bit = 1 << (id % 32);
            for (int x = bin(b.x); x <= bin(b.z); x++) bins[x][word] |= bit;
            for (int y = bin(b.y); y <= bin(b.w); y++) bins[y][2 + word] |= bit;
        }
        for (int[] bin : bins) for (int mask : bin) GLASS_INDEX.putInt(mask);
    }

    private static int bin(float uv) { return Mth.clamp((int) (uv * ATLAS_BINS), 0, ATLAS_BINS - 1); }

    private static Vector4f glass(TextureAtlas atlas, String name) {
        var sprite = atlas.getSprite(Identifier.withDefaultNamespace("block/" + name));
        return sprite == atlasGeneration ? new Vector4f(-1) : new Vector4f(sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1());
    }

    private static void fluid(int id, FluidModel model) {
        MATERIALS[id] = bounds(model.stillMaterial());
        MATERIALS[id + 1] = bounds(model.flowingMaterial());
        MATERIALS[id + 2] = bounds(model.overlayMaterial());
    }

    private static Vector4f bounds(Material.Baked material) {
        if (material == null) return new Vector4f(-1);
        var sprite = material.sprite();
        return new Vector4f(sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1());
    }

    public static boolean enabledForFrame() {
        return currentFrame != null;
    }

    public static void endFrame() {
        currentFrame = null;
        waveFrame = null;
    }

    public static RenderPipeline bind(RenderPipeline vanilla, RenderPass pass) {
        if (waveFrame != null) {
            var waving = (currentFrame == null ? WAVE_VARIANTS : COMBINED_VARIANTS).get(vanilla);
            if (waving != null && RenderSystem.getCompiledPipelineNullable(waving) != null) {
                pass.setUniform(WAVE_UNIFORM, waveFrame);
                if (currentFrame != null) pass.setUniform(UNIFORM, currentFrame);
                return waving;
            }
        }
        if (currentFrame == null) return vanilla;
        var wet = VARIANTS.get(vanilla);
        if (wet == null || RenderSystem.getCompiledPipelineNullable(wet) == null) return vanilla;
        pass.setUniform(UNIFORM, currentFrame);
        return wet;
    }

    private static float portion(WetWorldModule module, Slider slider) {
        return module.value(slider) * 0.01f;
    }

    private static float tile(double coordinate) {
        return (float) (coordinate - Math.floor(coordinate / 4096) * 4096);
    }
}
