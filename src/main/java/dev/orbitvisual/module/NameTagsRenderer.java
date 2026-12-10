package dev.orbitvisual.module;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.gui.GlassBackdrop;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import dev.orbitvisual.mixin.RenderTypeAccess;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.WeakHashMap;

public final class NameTagsRenderer {
    private static final RenderStateDataKey<Plate> PLATE = RenderStateDataKey.create(() -> "Orbit player nameplate");
    private static final Style FONT = Style.EMPTY.withFont(new FontDescription.Resource(OrbitVisual.id("world_lyrics")));
    private static final int PANEL = 0, FACE = 1, FACE_WITH_HAT = 2, HEALTH_BADGE = 3;
    private static RenderPipeline pipeline;
    private static boolean collectingWorld;
    private static SubmitNodeStorage batch;
    private static final DecimalFormat HEALTH = new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(Locale.forLanguageTag("ru")));
    private static final EquipmentSlot[] ARMOR = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };
    private static final WeakHashMap<AbstractClientPlayer, Plate> CACHE = new WeakHashMap<>();
    private static final int LIGHT = 0xf000f0;

    private record Label(FormattedCharSequence text, int width) {
        static Label of(String value, Font font) {
            var sequence = Component.literal(value).withStyle(FONT).getVisualOrderText();
            return new Label(sequence, font.width(sequence));
        }
    }

    private record Plate(int tick, Label name, Label health, float fraction, List<ItemStackRenderState> armor,
                         Identifier skin, RenderType material) {}

    private NameTagsRenderer() {}

    public static void initialize() {
        pipeline = RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
                .withLocation(OrbitVisual.id("pipeline/nametag"))
                .withVertexShader(OrbitVisual.id("core/nametag"))
                .withFragmentShader(OrbitVisual.id("core/nametag"))
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP)
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
                .withPrimitiveTopology(PrimitiveTopology.QUADS).withCull(false).build());
    }

    public static void extract(Avatar entity, AvatarRenderState state) {
        var client = Minecraft.getInstance();
        var module = OrbitVisual.nameTags();
        if (module == null || !module.enabled() || state.nameTag == null || state.nameTagAttachment == null
                || !(entity instanceof AbstractClientPlayer player) || entity == client.getCameraEntity()) {
            state.setData(PLATE, null);
            return;
        }
        var plate = CACHE.get(player);
        var skin = state.skin.body().texturePath();
        if (plate == null || plate.tick != player.tickCount || !plate.skin.equals(skin)) {
            var hp = TargetHealth.read(player);
            String number = hp.known() ? HEALTH.format(hp.value()) + (hp.percent() ? "%" : "") : "—";
            var armor = new ArrayList<ItemStackRenderState>(4);
            for (var slot : ARMOR) {
                var stack = player.getItemBySlot(slot);
                if (stack.isEmpty()) continue;
                var icon = new ItemStackRenderState();
                client.getItemModelResolver().updateForLiving(icon, stack, ItemDisplayContext.GUI, player);
                if (!icon.isEmpty()) armor.add(icon);
            }
            var material = plate != null && plate.skin.equals(skin) ? plate.material : RenderTypeAccess.orbitvisual$create("orbit_name_tag",
                    RenderSetup.builder(pipeline).withTexture("Sampler0", skin)
                            .withTexture("Sampler1", GlassBackdrop.WORLD_TEXTURE).createRenderSetup());
            plate = new Plate(player.tickCount, Label.of(player.getGameProfile().name(), client.font), Label.of(number, client.font),
                    hp.fraction(), List.copyOf(armor), skin, material);
            CACHE.put(player, plate);
        }
        state.setData(PLATE, plate);
    }

    public static void beginWorld() {
        collectingWorld = OrbitVisual.nameTags().enabled();
    }

    public static void endWorld() {
        collectingWorld = false;
        batch = null;
    }

    public static void render(RenderTarget target, CameraRenderState camera) {
        if (batch == null || target.getDepthTextureView() == null || target.getColorTextureView() == null) return;
        GlassBackdrop.captureForWorldMaterial(target);
        var view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        try {
            view.mul(camera.viewRotationMatrix);
            var dispatcher = Minecraft.getInstance().gameRenderer.featureRenderDispatcher();
            try (var frame = dispatcher.prepareFrame(batch);
                 var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Orbit world nameplates",
                         target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
                RenderSystem.bindDefaultUniforms(pass);
                FeatureRenderDispatcher.renderAllFeatures(pass, frame);
            }
        } finally {
            view.popMatrix();
            batch = null;
        }
    }

    public static boolean submit(AvatarRenderState state, PoseStack pose, CameraRenderState camera) {
        if (!collectingWorld) return false;
        var plate = state.getData(PLATE);
        if (plate == null || state.nameTag == null || state.nameTagAttachment == null) return false;
        var module = OrbitVisual.nameTags();
        if (!module.enabled()) return false;
        if (batch == null) batch = new SubmitNodeStorage();
        var collector = batch;
        var theme = ThemeModule.active();
        int tint = ARGB.opaque(theme.accent);
        int healthColor = plate.fraction < .30f ? 0xffff969e : ARGB.srgbLerp(.32f, tint, 0xffffffff);
        int background = ARGB.color(module.opacity(), ARGB.srgbLerp(.48f, 0xff172332, ARGB.opaque(theme.glass)));
        int chipColor = ARGB.srgbLerp(.30f, 0xff10212a, tint);
        var anchor = state.nameTagAttachment;
        float scale = module.scale();
        pose.pushPose();
        pose.translate(anchor.x, anchor.y + .22, anchor.z);
        pose.rotate(camera.orientation);
        pose.scale(scale, -scale, scale);

        float width = 4 + 13 + 4 + plate.name.width + 5 + 13 + plate.health.width + 4;
        float left = -width / 2;
        float top = plate.armor.isEmpty() ? -19 : -37;
        float chipX = left + 21 + plate.name.width + 5;
        float armorWidth = plate.armor.size() * 14 + 4;
        boolean hat = state.showHat;
        collector.submitCustomGeometry(pose, plate.material, (matrix, out) -> {
            shape(matrix, out, left, top, width, 19, 0, 9.5f, PANEL, background);
            shape(matrix, out, chipX, top + 3, 13 + plate.health.width, 13, .2f, 6.5f, HEALTH_BADGE, chipColor);
            if (!plate.armor.isEmpty())
                shape(matrix, out, -armorWidth / 2, -16, armorWidth, 16, 0, 8, PANEL, background);
            shape(matrix, out, left + 3, top + 3, 13, 13, .35f, 5, hat ? FACE_WITH_HAT : FACE, -1);

            float x = chipX + 3, y = top + 7;
            heartRow(matrix, out, x + .7f, y, 1.65f, healthColor);
            heartRow(matrix, out, x + 3.25f, y, 1.65f, healthColor);
            heartRow(matrix, out, x, y + 1, 5.6f, healthColor);
            heartRow(matrix, out, x + .5f, y + 2, 4.6f, healthColor);
            heartRow(matrix, out, x + 1.25f, y + 3, 3.1f, healthColor);
            heartRow(matrix, out, x + 2.15f, y + 4, 1.3f, healthColor);
        });

        pose.pushPose();
        pose.translate(0, 0, .8f);
        collector.submitText(pose, left + 21, top + 5, plate.name.text, false, Font.DisplayMode.NORMAL, LIGHT, 0xfff5f9fc, 0, 0);
        collector.submitText(pose, chipX + 10, top + 5, plate.health.text, false, Font.DisplayMode.NORMAL, LIGHT, healthColor, 0, 0);
        pose.popPose();
        for (int i = 0; i < plate.armor.size(); i++) {
            pose.pushPose();
            pose.translate((i - (plate.armor.size() - 1) / 2f) * 14, -8, 1.2f);
            pose.scale(13, -13, 1.4f);
            plate.armor.get(i).submit(pose, collector, LIGHT, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
        pose.popPose();
        return true;
    }

    private static void heartRow(PoseStack.Pose matrix, VertexConsumer out, float x, float y, float width, int color) {
        shape(matrix, out, x, y, width, 1, .7f, 0, PANEL, color);
    }

    private static void shape(PoseStack.Pose p, VertexConsumer out, float x, float y, float w, float h, float z,
                              float radius, int mode, int color) {
        float u = w / 2, v = h / 2;
        // The unlit material uses the two integer UV2 fields for the radius (in sixteenths) and surface type.
        int r = Math.round(radius * 16);
        out.addVertex(p, x, y, z).setColor(color).setUv(-u, -v).setUv2(r, mode);
        out.addVertex(p, x, y + h, z).setColor(color).setUv(-u, v).setUv2(r, mode);
        out.addVertex(p, x + w, y + h, z).setColor(color).setUv(u, v).setUv2(r, mode);
        out.addVertex(p, x + w, y, z).setColor(color).setUv(u, -v).setUv2(r, mode);
    }
}
