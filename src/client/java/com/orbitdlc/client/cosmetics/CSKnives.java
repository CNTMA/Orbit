package com.orbitdlc.client.cosmetics;

import com.geckolib.cache.GeckoLibResources;
import com.geckolib.cache.model.BakedGeoModel;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.module.player.Viewmodel;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity.SwingDescription;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class CSKnives extends Module {
    private static final String DEFAULT_KNIFE = "butterfly";
    private static final String PATH = "cs_knives/";
    private static final List<String> ACTIONS = List.of("Анимации", "Вторая рука", "Вид от третьего лица");
    private static final List<Knife> KNIVES = loadCatalog();
    public static final CSKnives INSTANCE = new CSKnives();

    private Knife selected = find(DEFAULT_KNIFE);
    private final HandState main = new HandState();
    private final HandState off = new HandState();
    private KeyMapping inspect;
    private LocalPlayer lastPlayer;
    private boolean animations = true;
    private boolean offhand;
    private boolean thirdPerson = true;
    private int size = 100;

    private record Knife(String id, String name, String asset, Identifier model, Identifier texture, Identifier fallback,
                         DisplayTransform right, DisplayTransform left) {
        CosmeticMotion clip(String name) { return CosmeticMotion.clip(PATH + asset, name); }

        Identifier texture(Minecraft client) {
            return fallback != null && client.getResourceManager().getResource(texture).isEmpty() ? fallback : texture;
        }
    }

    private record DisplayTransform(Vector3f translation, Vector3f rotation, Vector3f scale) {
        void apply(PoseStack pose) {
            pose.translate(translation.x / 16f, translation.y / 16f, translation.z / 16f);
            pose.rotateDegrees(Axis.XP, rotation.x);
            pose.rotateDegrees(Axis.YP, rotation.y);
            pose.rotateDegrees(Axis.ZP, rotation.z);
            pose.scale(scale.x, scale.y, scale.z);
        }
    }

    private static final class HandState {
        Item item;
        BakedGeoModel model;
        int slot = -1;
        SwingDescription lastSwing;
        CosmeticMotion playing = CosmeticMotion.NONE;
        long started;
        int swings;
        int inspections;
        boolean inspectRequested;

        void clear() {
            item = null;
            model = null;
            slot = -1;
            lastSwing = null;
            playing = CosmeticMotion.NONE;
            started = 0;
            swings = inspections = 0;
            inspectRequested = false;
        }

        void play(CosmeticMotion clip, long now) {
            if (clip.duration() > 0) {
                playing = clip;
                started = now;
            }
        }
    }

    private CSKnives() { super("cs_knives", Category.VISUALS); }

    @Override
    public String description() { return "Replaces held swords with animated knife models."; }

    public void register() {
        inspect = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.orbitdlc.cs_knives_inspect",
                InputConstants.KEY_V, KeyMapping.Category.MISC));
    }

    public void tick(Minecraft client) {
        boolean inspectPressed = false;
        while (inspect.consumeClick()) inspectPressed = true;
        if (!isEnabled()) return;
        if (client.player != lastPlayer) {
            clearHands();
            lastPlayer = client.player;
        }
        if (client.player == null || client.level == null) return;
        boolean hasMain = sword(client.player.getMainHandItem());
        boolean hasOff = supports(InteractionHand.OFF_HAND, client.player.getOffhandItem());
        if (!hasMain) main.clear();
        if (!hasOff) off.clear();
        if (inspectPressed && animations && client.gui.screen() == null) {
            if (hasMain) main.inspectRequested = true;
            else if (hasOff) off.inspectRequested = true;
        }
    }

    public static boolean submitFirstPerson(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
                                            InteractionHand hand, ItemStack stack,
                                            PoseStack pose, SubmitNodeCollector collector, int light, float equip) {
        var module = INSTANCE;
        if (!module.isEnabled() || hands.isScoping || !module.supports(hand, stack) || player.avatarRenderState == null
                || module.selected == null) return false;
        var knife = module.selected;
        var model = GeckoLibResources.getBakedModels().getModel(knife.model);
        if (model.isMissingno()) return false;

        var state = hand == InteractionHand.MAIN_HAND ? module.main : module.off;
        var client = Minecraft.getInstance();
        int slot = hand == InteractionHand.MAIN_HAND && client.player != null
                ? client.player.getInventory().getSelectedSlot() : -1;
        var avatar = player.avatarRenderState;
        var arm = hand == InteractionHand.MAIN_HAND ? avatar.mainArm : avatar.mainArm.getOpposite();
        long now = System.nanoTime();
        if (state.item != stack.getItem() || state.model != model || state.slot != slot) {
            state.item = stack.getItem();
            state.model = model;
            state.slot = slot;
            state.lastSwing = null;
            state.playing = CosmeticMotion.NONE;
            if (module.animations) state.play(knife.clip("draw"), now);
        }

        var swing = avatar.currentSwing;
        if (module.animations && swing != null && swing != state.lastSwing && swing.hand() == hand) {
            state.swings = state.swings % 3 + 1;
            state.play(knife.clip("melee_" + state.swings), now);
            state.inspectRequested = false;
        }
        state.lastSwing = swing;
        if (module.animations && state.inspectRequested) {
            var clip = knife.clip(state.inspections == 0 ? "inspect" : "inspect_" + state.inspections);
            if (clip == CosmeticMotion.NONE) {
                state.inspections = 0;
                clip = knife.clip("inspect");
            }
            state.inspections++;
            state.play(clip, now);
            state.inspectRequested = false;
        }

        float elapsed = (now - state.started) * 1e-9f;
        if (!module.animations || elapsed >= state.playing.duration()) state.playing = CosmeticMotion.NONE;
        CosmeticMotion motion = state.playing;
        boolean idle = motion == CosmeticMotion.NONE;
        if (idle) {
            motion = knife.clip("static_idle");
            elapsed = module.animations && motion.duration() > 0 ? (float) ((now * 1e-9) % motion.duration()) : 0f;
        }
        pose.pushPose();
        try {
            Viewmodel.transform(pose, arm);
            float side = arm == HumanoidArm.RIGHT ? 1f : -1f;
            float scale = module.size / 100f;
            pose.translate(side * 0.09f, -0.12f - 0.12f * equip, -0.08f);
            pose.translate(0f, 0f, -1.2f);
            pose.scale(side * scale, scale, scale);
            pose.translate(0f, 0f, 1.2f);
            boolean supportHand = hand == InteractionHand.MAIN_HAND && hands.offHandItem.isEmpty();
            if (!avatar.isInvisible) {
                CSKnivesArms.submit(pose, collector, model, avatar, arm, supportHand, motion, elapsed, light);
            }
            pose.pushPose();
            try {
                // Skeleton's weapon track has a different origin. Its arms use the standard origin.
                if ("skeleton".equals(knife.id)) pose.translate(0f, 0.57f, -1.18f);
                CosmeticLayer.submitGeometry(pose, collector, model, knife.texture(client), motion, elapsed, false,
                        light, OverlayTexture.NO_OVERLAY, supportHand ? null : "knife_and_left");
            } finally {
                pose.popPose();
            }
        } finally {
            pose.popPose();
        }
        return true;
    }

    public static boolean submitThirdPerson(ArmedEntityRenderState entity, ItemStack stack, HumanoidArm arm,
                                            PoseStack pose, SubmitNodeCollector collector, int light, int overlay) {
        var module = INSTANCE;
        var client = Minecraft.getInstance();
        if (!module.isEnabled() || !module.thirdPerson || module.selected == null || client.player == null
                || !(entity instanceof AvatarRenderState avatar) || avatar.id != client.player.getId()
                || !module.supports(arm == avatar.mainArm ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, stack)) {
            return false;
        }
        var knife = module.selected;
        var model = GeckoLibResources.getBakedModels().getModel(knife.model);
        if (model.isMissingno() || model.topLevelBones().length == 0) return false;
        var root = model.topLevelBones()[0];
        pose.pushPose();
        try {
            (arm == HumanoidArm.RIGHT ? knife.right : knife.left).apply(pose);
            pose.translate(-root.pivotX() / 16f, -root.pivotY() / 16f, -root.pivotZ() / 16f);
            CosmeticLayer.submitGeometry(pose, collector, model, knife.texture(client),
                    CosmeticMotion.NONE, 0, false, light, overlay, "knife_and_left");
        } finally {
            pose.popPose();
        }
        return true;
    }

    private static boolean sword(ItemStack stack) {
        return stack.is(ItemTags.SWORDS) && SwordCosmetics.replacement(stack) == null;
    }

    private boolean supports(InteractionHand hand, ItemStack stack) {
        return (hand == InteractionHand.MAIN_HAND || offhand) && sword(stack);
    }

    @Override
    protected void onDisable() {
        clearHands();
        lastPlayer = null;
    }

    private void clearHands() {
        main.clear();
        off.clear();
    }

    @Override
    public JsonObject saveSettings() {
        var settings = super.saveSettings();
        settings.addProperty("knife", selected == null ? DEFAULT_KNIFE : selected.id);
        settings.addProperty("animations", animations);
        settings.addProperty("offhand", offhand);
        settings.addProperty("thirdPerson", thirdPerson);
        settings.addProperty("size", size);
        return settings;
    }

    @Override
    public void loadSettings(JsonObject settings) {
        selected = find(settings.has("knife") ? settings.get("knife").getAsString() : DEFAULT_KNIFE);
        animations = !settings.has("animations") || settings.get("animations").getAsBoolean();
        offhand = settings.has("offhand") && settings.get("offhand").getAsBoolean();
        thirdPerson = !settings.has("thirdPerson") || settings.get("thirdPerson").getAsBoolean();
        size = Math.clamp(settings.has("size") ? settings.get("size").getAsInt() : 100, 60, 145);
        clearHands();
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("CSKnives", parent) {
            @Override
            protected void init() {
                bind("Осмотр ножа", 0, inspect);
                int y = choicesAt(ACTIONS, CSKnives.this::option, CSKnives.this::toggle, 24);
                choicesAt(KNIVES.stream().map(Knife::name).toList(), index -> selected == KNIVES.get(index),
                        index -> {
                            selected = KNIVES.get(index);
                            clearHands();
                        }, y + 30);
                slider("Размер в руке", "%", y, 60, 145, () -> size, value -> size = value);
            }

            @Override
            protected String summary() { return selected == null ? "Модели не найдены" : selected.name; }
        };
    }

    private boolean option(int index) {
        return switch (index) {
            case 0 -> animations;
            case 1 -> offhand;
            default -> thirdPerson;
        };
    }

    private void toggle(int index) {
        switch (index) {
            case 0 -> { animations = !animations; clearHands(); }
            case 1 -> { offhand = !offhand; off.clear(); }
            default -> thirdPerson = !thirdPerson;
        }
    }

    private static Knife find(String id) {
        return KNIVES.stream().filter(knife -> knife.id.equals(id)).findFirst()
                .orElse(KNIVES.isEmpty() ? null : KNIVES.getFirst());
    }

    private static List<Knife> loadCatalog() {
        try (var data = CSKnives.class.getResourceAsStream("/assets/orbitdlc/cs_knives/catalog.json")) {
            if (data == null) throw new IOException("Missing CSKnives catalog");
            var json = JsonParser.parseReader(new InputStreamReader(data, StandardCharsets.UTF_8)).getAsJsonObject();
            var knives = new ArrayList<Knife>();
            for (var element : json.getAsJsonArray("items")) {
                var entry = element.getAsJsonObject();
                String key = entry.get("key").getAsString();
                String asset = entry.has("asset") ? entry.get("asset").getAsString() : key;
                var fallback = entry.has("textureFallback") ? textureId(entry.get("textureFallback").getAsString()) : null;
                var transforms = entry.getAsJsonObject("transforms");
                knives.add(new Knife(key, entry.get("name").getAsString(), asset, OrbitDLC.id(PATH + asset),
                        textureId(key), fallback,
                        transform(transforms.getAsJsonObject("thirdperson_righthand")),
                        transform(transforms.getAsJsonObject("thirdperson_lefthand"))));
            }
            return List.copyOf(knives);
        } catch (IOException | RuntimeException error) {
            OrbitDLC.LOGGER.warn("Could not load CSKnives catalog", error);
            return List.of();
        }
    }

    private static Identifier textureId(String key) {
        return OrbitDLC.id("textures/" + PATH + "finishes/" + key + ".png");
    }

    private static DisplayTransform transform(JsonObject block) {
        if (block == null) return new DisplayTransform(new Vector3f(), new Vector3f(), new Vector3f(1f));
        return new DisplayTransform(vector(block.getAsJsonArray("translation"), 0),
                vector(block.getAsJsonArray("rotation"), 0), vector(block.getAsJsonArray("scale"), 1));
    }

    private static Vector3f vector(JsonArray array, float fallback) {
        if (array == null || array.size() != 3) return new Vector3f(fallback);
        return new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
    }
}
