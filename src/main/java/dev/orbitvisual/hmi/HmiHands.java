package dev.orbitvisual.hmi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

public final class HmiHands {
    public interface VanillaParts {
        void arm(PoseStack pose, SubmitNodeCollector output, int light, HumanoidArm arm, PlayerRenderState player);
        void map(PoseStack pose, SubmitNodeCollector output, int light, ItemStack stack, boolean main, FirstPersonHandsAndItemsRenderState hands);
    }

    private static final BlockDisplayContext BLOCK_CONTEXT = BlockDisplayContext.create();
    private static LocalPlayer owner;
    private static ClientLevel level;
    private static Item previousMain = Items.AIR, previousOff = Items.AIR;
    private static boolean mainChanged, offChanged;
    private static long lastFrame;
    private static float seconds;
    private static HmiLua.Frame current;

    private HmiHands() {}

    /** Only set during first-person model resolution and submission. */
    public static HmiLua.Frame currentFrame() { return current; }

    public static boolean active() {
        var module = OrbitVisual.holdMyItems();
        return module != null && module.enabled() && HmiLua.ready();
    }

    public static void reset() {
        if (owner != null) HmiLua.reset();
        owner = null;
        level = null;
        current = null;
        previousMain = previousOff = Items.AIR;
        mainChanged = offChanged = false;
        lastFrame = 0;
        seconds = 0;
    }

    public static void beginFrame() {
        var client = Minecraft.getInstance();
        var module = OrbitVisual.holdMyItems();
        if (module == null || !module.enabled() || client.player == null || client.level == null) {
            if (owner != null) reset();
            return;
        }
        if (owner != client.player || level != client.level) {
            if (owner != null) reset();
            owner = client.player;
            level = client.level;
        }
        if (!HmiLua.ready()) return;
        long now = System.nanoTime();
        seconds = client.isPaused() ? 0f : Math.min(0.05f, (now - lastFrame) * 1.0e-9f);
        lastFrame = now;
    }

    public static boolean render(VanillaParts vanilla, PlayerRenderState state, FirstPersonHandsAndItemsRenderState hands,
                                 float partialTick, InteractionHand hand, ItemStack equipped, float equip,
                                 PoseStack pose, SubmitNodeCollector output, int light) {
        if (owner == null || !active()) return false;
        if (hands.isScoping || state.avatarRenderState == null) return true;
        boolean main = hand == InteractionHand.MAIN_HAND;
        HumanoidArm arm = main ? state.avatarRenderState.mainArm : state.avatarRenderState.mainArm.getOpposite();
        boolean right = arm == HumanoidArm.RIGHT;
        int side = right ? 1 : -1;
        ItemStack item = equipped;
        if (owner.isUsingItem() && owner.getUsedItemHand() != hand) {
            var other = owner.getUseItem();
            if (other.getUseAnimation() == ItemUseAnimation.BOW
                    || other.getUseAnimation() == ItemUseAnimation.CROSSBOW && !CrossbowItem.isCharged(other)) item = ItemStack.EMPTY;
        }
        if (main) {
            mainChanged = item.getItem() != previousMain;
            previousMain = item.getItem();
        } else {
            offChanged = item.getItem() != previousOff;
            previousOff = item.getItem();
        }
        float mainSwing = HmiSwing.progress(owner, true, partialTick), offSwing = HmiSwing.progress(owner, false, partialTick);
        var animations = OrbitVisual.swingAnimations();
        boolean customSwing = animations != null && animations.applies(state, hand, item)
                && !owner.isUsingItem() && !owner.isAutoSpinAttack() && !item.has(DataComponents.MAP_ID)
                && !item.is(Items.CROSSBOW);
        float gripSwing = mainSwing;
        if (customSwing) mainSwing = 0;
        var frame = frame(item, hand, right, main, main ? mainSwing : offSwing, equip, mainSwing, offSwing);
        pose.pushPose();
        try {
            if (customSwing) animations.swingHand(pose, arm, gripSwing);
            HmiLua.handPose(frame, pose);
            if (!item.isEmpty()) pose.translate(0.0, -0.35, 0.2);
            pose.pushPose();
            try {
                HmiLua.relativePose(frame, pose);
                if (!item.isEmpty()) {
                    pose.translate(1.5 * side, -0.3, -0.6);
                    pose.rotateAround(Axis.XP.rotationDegrees(15), 0.5f * side, 0.5f, 0.5f);
                    pose.rotateAround(Axis.YP.rotationDegrees(35 * side), 0.5f * side, 0.5f, 0.5f);
                    pose.rotateAround(Axis.ZP.rotationDegrees(-65 * side), 0.5f * side, 0.5f, 0.5f);
                    pose.scale(0.9f, 0.9f, 0.9f);
                }
                if (!state.avatarRenderState.isInvisible) {
                    int emission = Block.byItem(item.getItem()).defaultBlockState().getLightEmission();
                    vanilla.arm(pose, output, LightCoordsUtil.lightCoordsWithEmission(light, emission), arm, state);
                }
            } finally {
                pose.popPose();
            }
            pose.pushPose();
            try {
                BlockState block = Block.byItem(item.getItem()).defaultBlockState();
                boolean renderBlock = asBlock(item, block);
                pose.translate(0.5 * side, -0.15, -0.85);
                pose.rotateAround(Axis.XP.rotationDegrees(15f), 0.5f, 0.5f, 0.5f);
                pose.scale(0.9f, 0.9f, 0.9f);
                if (renderBlock) frame = frame(item, hand, right, main, 0, equip, mainSwing, offSwing);
                HmiLua.itemPose(frame, pose);
                if (renderBlock) {
                    drawBlock(block, side, pose, output, light);
                    if (!right) pose.translate(1, 0, 0);
                } else if (item.has(DataComponents.MAP_ID)) {
                    pose.pushPose();
                    try {
                        pose.translate(-0.05 * side, 0.2, 0.1);
                        pose.rotateDegrees(Axis.YP, -12 * side);
                        vanilla.map(pose, output, light, item, main, hands);
                    } finally {
                        pose.popPose();
                    }
                } else {
                    ItemStack display = HmiGameApi.renderStack(main, item);
                    if (display == item && detachedDisplay(item.getUseAnimation())) {
                        // The hand script poses a using shield/brush/trident. A separate display stack prevents
                        // the vanilla use predicate from applying the in-use model a second time.
                        display = new ItemStack(item.getItem(), item.getCount());
                        display.copyFrom(DataComponents.ENCHANTMENTS, item);
                        display.copyFrom(DataComponents.ITEM_MODEL, item);
                        display.copyFrom(DataComponents.CUSTOM_MODEL_DATA, item);
                        display.copyFrom(DataComponents.CUSTOM_DATA, item);
                    }
                    if (!display.isEmpty()) drawItem(frame, display, right, pose, output, light);
                }
                if (!detachedDisplay(item.getUseAnimation())) HmiParticles.draw(pose, output, hand, true, light, seconds);
            } finally {
                pose.popPose();
            }
        } finally {
            pose.popPose();
            HmiGameApi.resetRenderStacks();
        }
        HmiParticles.draw(pose, output, hand, false, light, seconds);
        return true;
    }

    private static boolean detachedDisplay(ItemUseAnimation use) {
        return use == ItemUseAnimation.BLOCK || use == ItemUseAnimation.BRUSH || use == ItemUseAnimation.TRIDENT;
    }

    private static HmiLua.Frame frame(ItemStack stack, InteractionHand hand, boolean right, boolean main,
                                      float swing, float equip, float mainSwing, float offSwing) {
        return new HmiLua.Frame(owner, stack, hand, right, main, swing, seconds, equip, mainSwing, offSwing,
                mainChanged, offChanged, HmiSwing.event(owner, true), HmiSwing.event(owner, false),
                HmiSwing.interact(owner, main), HmiSwing.blockBreaking(owner));
    }

    private static void drawItem(HmiLua.Frame frame, ItemStack item, boolean right, PoseStack pose, SubmitNodeCollector output, int light) {
        var previous = current;
        current = frame;
        try {
            var model = new ItemStackRenderState();
            var display = right ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
            Minecraft.getInstance().getItemModelResolver().updateForLiving(model, item, display, owner);
            model.submit(pose, output, light, OverlayTexture.NO_OVERLAY, 0);
        } finally {
            current = previous;
        }
    }

    private static boolean asBlock(ItemStack item, BlockState block) {
        return block.getBlock() != Blocks.AIR && !block.typeHolder().is(BlockTags.INSIDE_STEP_SOUND_BLOCKS)
                && !block.typeHolder().is(BlockTags.CROPS) && item.getUseAnimation() != ItemUseAnimation.EAT
                && item.getItem() != Items.REDSTONE && !item.typeHolder().is(ItemTags.BANNERS)
                && !item.typeHolder().is(ItemTags.SKULLS) && HmiGameApi.renderAsBlock(item);
    }

    private static void drawBlock(BlockState state, int side, PoseStack pose, SubmitNodeCollector output, int light) {
        pose.translate(0.22 * side, 0.25, 0.2);
        if (state.getBlock() == Blocks.LEVER || state.typeHolder().is(BlockTags.BUTTONS)) {
            state = state.setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR);
        }
        if (BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("torch")
                || state.getBlock() instanceof LanternBlock || state.typeHolder().is(BlockTags.ALL_HANGING_SIGNS)) {
            pose.translate(-0.05 * side, 0.0, 0.0);
            pose.scale(1.75f, 1.75f, 1.75f);
        } else {
            pose.translate(-0.25 * side, -0.05, 0.0);
        }
        if (side < 0) pose.translate(-0.3, 0, 0);
        pose.scale(0.3f, 0.3f, 0.3f);
        pose.translate(-0.9 * side, -0.45, -0.7);
        if (state.getBlock() == Blocks.BELL) state = state.setValue(BlockStateProperties.BELL_ATTACHMENT, BellAttachType.CEILING);
        var resolver = new BlockModelResolver(Minecraft.getInstance().getModelManager());
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            pose.pushPose();
            try {
                pose.translate(0, 1, 0);
                submitBlock(resolver, state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), pose, output, light);
            } finally {
                pose.popPose();
            }
        }
        submitBlock(resolver, state, pose, output, light);
    }

    private static void submitBlock(BlockModelResolver resolver, BlockState state, PoseStack pose, SubmitNodeCollector output, int light) {
        var model = new BlockModelRenderState();
        resolver.update(model, state, BLOCK_CONTEXT);
        var sources = Minecraft.getInstance().getBlockColors().getTintSources(state);
        if (!sources.isEmpty()) {
            var tints = model.tintLayers();
            for (int i = 0; i < Math.min(tints.size(), sources.size()); i++) {
                tints.set(i, sources.get(i).colorInWorld(state, level, owner.blockPosition()));
            }
        }
        model.submit(pose, output, light, OverlayTexture.NO_OVERLAY, 0);
    }
}
