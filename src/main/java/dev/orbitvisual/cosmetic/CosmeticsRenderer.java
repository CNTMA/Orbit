package dev.orbitvisual.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.module.Cosmetics.Piece;
import dev.orbitvisual.module.Cosmetics.Slot;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import java.util.EnumMap;

public final class CosmeticsRenderer {
    private CosmeticsRenderer() {}

    public static void initialize() {
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, layers, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatar) layers.register(new Wearables(avatar));
        });
        CompanionPet.initialize();
    }

    private static final class Wearables extends RenderLayer<AvatarRenderState, PlayerModel> {
        private final EnumMap<Piece, Accessory> models = new EnumMap<>(Piece.class);

        Wearables(AvatarRenderer<?> parent) {
            super(parent);
        }

        @Override public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state,
                                     float yaw, float pitch) {
            var owner = Minecraft.getInstance().player;
            if (owner == null || state.id != owner.getId() || state.isInvisible || state.isSpectator) return;
            var wardrobe = OrbitVisual.cosmetics();
            Piece back = wardrobe.equipped(Slot.BACK), head = wardrobe.equipped(Slot.HEAD);
            if (back != null) {
                pose.pushPose();
                getParentModel().root().translateAndRotate(pose);
                getParentModel().body.translateAndRotate(pose);
                pose.translate(0, 2 / 16f, 2.2f / 16);
                models.computeIfAbsent(back, Accessory::new).draw(collector, pose, light, new Animation(state.ageInTicks, state.walkAnimationSpeed, state.isFallFlying ? 1 : 0));
                pose.popPose();
            }
            if (head != null) {
                pose.pushPose();
                getParentModel().root().translateAndRotate(pose);
                getParentModel().head.translateAndRotate(pose);
                pose.translate(0, -8 / 16f, 0);
                models.computeIfAbsent(head, Accessory::new).draw(collector, pose, light, new Animation(state.ageInTicks, state.walkAnimationSpeed, 0));
                pose.popPose();
            }
        }
    }

    record Animation(float ticks, float walk, float stance) {}

    /** Keeps frame-specific animation values immutable until Minecraft renders the submitted model. */
    static final class Accessory extends Model<Animation> {
        private final Piece piece;
        private final Identifier texture;

        Accessory(Piece piece) {
            super(CosmeticModels.create(piece), RenderTypes::entityCutout);
            this.piece = piece;
            this.texture = OrbitVisual.id("textures/entity/cosmetics/" + piece.key + ".png");
        }

        @Override public void setupAnim(Animation motion) {
            resetPose();
            CosmeticModels.animate(piece, root(), motion.ticks, motion.walk, motion.stance);
        }

        void draw(SubmitNodeCollector collector, PoseStack pose, int light, Animation motion) {
            collector.submitModel(this, motion, pose, texture, light, OverlayTexture.NO_OVERLAY, 0);
        }
    }
}
