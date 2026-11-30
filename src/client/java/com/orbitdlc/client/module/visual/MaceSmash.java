package com.orbitdlc.client.module.visual;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.render.VisualColor;
import com.orbitdlc.client.ui.ModuleSettings;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.Optional;

public final class MaceSmash extends Module {
    public static final MaceSmash INSTANCE = new MaceSmash();
    private static final int LIMIT = 4;
    private static final int UNIFORM_BYTES = 144 + LIMIT * 16;
    private static final long CONFIRMATION_WINDOW = 1_100_000_000L;
    private static final RenderPipeline PIPELINE = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(OrbitDLC.id("pipeline/mace_smash"))
            .withVertexShader(OrbitDLC.id("core/wet_world"))
            .withFragmentShader(OrbitDLC.id("core/mace_smash"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withColorTargetState(ColorTargetState.DEFAULT).withCull(false)
            .withBindGroupLayout(BindGroupLayout.builder()
                    .withUniform("DepthSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("SceneSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("MaceImpact", UniformType.UNIFORM_BUFFER).build())
            .build());

    private enum Setting {
        RADIUS("radius", "Wave radius", " m", 10, 3, 24),
        DURATION("duration", "Duration", " ms", 1250, 400, 2400),
        WIDTH("width", "Wave width", " cm", 42, 12, 110),
        BLOOM("bloom", "Bloom", "%", 110, 0, 175),
        BEAM_HEIGHT("beamHeight", "Beam height", " m", 10, 0, 26),
        BEAM_WIDTH("beamWidth", "Beam width", " cm", 36, 10, 130),
        SHAKE("shake", "Block shake", "%", 68, 0, 100),
        GLITCH("glitch", "Glitch", "%", 64, 0, 100),
        SPARKS("sparks", "Sparks", "%", 75, 0, 100);

        final String key, label, unit;
        final int initial, min, max;
        Setting(String key, String label, String unit, int initial, int min, int max) {
            this.key = key;
            this.label = label;
            this.unit = unit;
            this.initial = initial;
            this.min = min;
            this.max = max;
        }
    }

    private record Pending(ClientLevel level, int target, long time) {}
    private record Impact(Vec3 position, long time) {}
    private final ArrayDeque<Pending> pending = new ArrayDeque<>();
    private final ArrayDeque<Impact> impacts = new ArrayDeque<>();
    private final EnumMap<Setting, Integer> values = new EnumMap<>(Setting.class);
    private final Matrix4f inverse = new Matrix4f();
    private ClientLevel impactLevel;
    private GpuBuffer uniforms;
    private TextureTarget scene;
    private VisualColor color = VisualColor.ORIGINAL;
    private boolean smashOnly;
    private boolean includeMobs;
    private boolean echoes = true;

    private MaceSmash() {
        super("mace_smash", Category.VISUALS);
        for (var setting : Setting.values()) values.put(setting, setting.initial);
    }

    @Override public String description() {
        return "A terrain shockwave, glitched blocks and a luminous beam on confirmed mace hits.";
    }

    public void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            pending.clear();
            impacts.clear();
            impactLevel = null;
        });
        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
            var client = Minecraft.getInstance();
            if (isEnabled() && level instanceof ClientLevel world && player == client.player
                    && player.getItemInHand(hand).is(Items.MACE)
                    && target instanceof LivingEntity && (includeMobs || target instanceof Player)) {
                long now = System.nanoTime();
                pending.removeIf(attempt -> attempt.level() != world || now - attempt.time() >= CONFIRMATION_WINDOW);
                if (pending.size() == 8) pending.removeFirst();
                pending.addLast(new Pending(world, target.getId(), now));
            }
            return InteractionResult.PASS;
        });
    }

    public void confirm(ClientboundDamageEventPacket packet) {
        var client = Minecraft.getInstance();
        if (!isEnabled() || client.player == null || client.level == null || pending.isEmpty()) return;
        if (packet.sourceCauseId() != client.player.getId() || packet.sourceDirectId() != client.player.getId()) return;
        var type = packet.sourceType();
        if (!type.is(DamageTypes.MACE_SMASH) && (smashOnly || !type.is(DamageTypes.PLAYER_ATTACK))) return;
        long now = System.nanoTime();
        var level = client.level;
        int targetId = packet.entityId();
        pending.removeIf(attempt -> attempt.level() != level || now - attempt.time() >= CONFIRMATION_WINDOW);
        if (!pending.removeIf(attempt -> attempt.target() == targetId)) return;
        if (!(level.getEntity(targetId) instanceof LivingEntity target) || (!includeMobs && !(target instanceof Player))) return;

        var position = target.position();
        var ground = level.clip(new ClipContext(position.add(0, .3, 0), position.add(0, -9, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player));
        impactLevel = level;
        if (impacts.size() == LIMIT) impacts.removeFirst();
        impacts.addLast(new Impact(ground.getType() == HitResult.Type.BLOCK ? ground.getLocation() : position, now));
    }

    public void render(RenderTarget target, Camera camera) {
        if (!isEnabled()) return;
        if (impactLevel != Minecraft.getInstance().level) {
            impacts.clear();
            impactLevel = null;
        }
        if (impacts.isEmpty() || target.getColorTextureView() == null || target.getDepthTextureView() == null) return;
        long now = System.nanoTime(), duration = value(Setting.DURATION) * 1_000_000L;
        impacts.removeIf(impact -> now - impact.time() >= duration);
        if (impacts.isEmpty()) return;

        var device = RenderSystem.getDevice();
        try (var stack = MemoryStack.stackPush()) {
            var source = target.getColorTexture();
            if (scene != null && scene.getColorTexture().getFormat() != source.getFormat()) releaseGpu();
            if (scene == null) scene = new TextureTarget("MaceSmash scene", target.width, target.height, source.getFormat(), null);
            else if (scene.width != target.width || scene.height != target.height) scene.resize(target.width, target.height);
            if (uniforms == null) uniforms = device.createBuffer(() -> "MaceSmash", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_BYTES);
            scene.copyColorFrom(target);

            var data = stack.calloc(UNIFORM_BYTES);
            camera.getViewRotationProjectionMatrix(inverse).invert().get(0, data);
            data.position(64);
            data.putFloat(device.getDeviceInfo().isZZeroToOne() ? 1 : 0).putFloat(impacts.size())
                    .putFloat(echoes ? 1 : 0).putFloat(0);
            data.putFloat(value(Setting.RADIUS)).putFloat(value(Setting.WIDTH) / 100f)
                    .putFloat(value(Setting.BEAM_HEIGHT)).putFloat(value(Setting.BLOOM) / 100f);
            data.putFloat(value(Setting.SHAKE) / 100f).putFloat(value(Setting.GLITCH) / 100f)
                    .putFloat(value(Setting.SPARKS) / 100f).putFloat(value(Setting.BEAM_WIDTH) / 100f);
            int rgb = color.isOriginal() ? 0x9B70FF : color.renderColor();
            data.putFloat((rgb >> 16 & 255) / 255f).putFloat((rgb >> 8 & 255) / 255f).putFloat((rgb & 255) / 255f).putFloat(0);
            var viewpoint = camera.position();
            data.putFloat((float) (viewpoint.x % 4096)).putFloat((float) (viewpoint.y % 4096))
                    .putFloat((float) (viewpoint.z % 4096)).putFloat(0);
            for (var impact : impacts) {
                var offset = impact.position().subtract(viewpoint);
                data.putFloat((float) offset.x).putFloat((float) offset.y).putFloat((float) offset.z)
                        .putFloat((now - impact.time()) / (float) duration);
            }
            data.position(0);
            var encoder = device.createCommandEncoder();
            encoder.writeToBuffer(uniforms.slice(), data);
            var samplers = RenderSystem.getSamplerCache();
            try (var pass = encoder.createRenderPass(() -> "OrbitDLC MaceSmash", target.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
                pass.setUniform("MaceImpact", uniforms);
                pass.setUniform("DepthSampler", target.getDepthTextureView(), samplers.getClampToEdge(FilterMode.NEAREST));
                pass.setUniform("SceneSampler", scene.getColorTextureView(), samplers.getClampToEdge(FilterMode.LINEAR));
                pass.draw(3, 1, 0, 0);
            }
        } catch (RuntimeException error) {
            OrbitDLC.LOGGER.warn("MaceSmash could not render", error);
            setEnabled(false);
        }
    }

    private int value(Setting setting) { return values.get(setting); }

    private void releaseGpu() {
        if (scene != null) scene.destroyBuffers();
        if (uniforms != null) uniforms.close();
        scene = null;
        uniforms = null;
    }

    @Override protected void onDisable() { close(); }

    public void close() {
        impacts.clear();
        pending.clear();
        impactLevel = null;
        releaseGpu();
    }

    @Override public JsonObject saveSettings() {
        var json = super.saveSettings();
        for (var entry : values.entrySet()) json.addProperty(entry.getKey().key, entry.getValue());
        json.addProperty("color", color.name());
        json.addProperty("onlySmash", smashOnly);
        json.addProperty("includeMobs", includeMobs);
        json.addProperty("echoes", echoes);
        return json;
    }

    @Override public void loadSettings(JsonObject json) {
        for (var setting : Setting.values()) {
            int value = json.has(setting.key) ? json.get(setting.key).getAsInt() : setting.initial;
            values.put(setting, Math.clamp(value, setting.min, setting.max));
        }
        color = VisualColor.load(json);
        smashOnly = json.has("onlySmash") && json.get("onlySmash").getAsBoolean();
        includeMobs = json.has("includeMobs") && json.get("includeMobs").getAsBoolean();
        echoes = !json.has("echoes") || json.get("echoes").getAsBoolean();
    }

    public ModuleSettings settings(Screen parent) {
        return new ModuleSettings("MaceSmash", parent) {
            @Override protected void init() {
                chip("Color · " + color.label, 0, button -> {
                    color = color.next();
                    button.setMessage(Component.literal("Color · " + color.label));
                });
                int y = 25;
                for (var setting : Setting.values()) {
                    slider(setting.label, setting.unit, y, setting.min, setting.max,
                            () -> value(setting), v -> values.put(setting, v));
                    y += 22;
                }
                toggleAt("Wave echoes", y, () -> echoes, () -> echoes = !echoes);
                toggleAt("Only falling smashes", y + 22, () -> smashOnly, () -> smashOnly = !smashOnly);
                toggleAt("Include mobs", y + 44, () -> includeMobs, () -> includeMobs = !includeMobs);
            }
        };
    }
}