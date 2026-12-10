package dev.orbitvisual.module;

import net.minecraft.client.renderer.blockentity.ConduitRenderer;
import net.minecraft.client.renderer.blockentity.state.BannerRenderState;
import net.minecraft.client.renderer.blockentity.state.BellRenderState;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.client.renderer.blockentity.state.ConduitRenderState;
import net.minecraft.client.renderer.blockentity.state.CopperGolemStatueRenderState;
import net.minecraft.client.renderer.blockentity.state.DecoratedPotRenderState;
import net.minecraft.client.renderer.blockentity.state.EnchantTableRenderState;
import net.minecraft.client.renderer.blockentity.state.LecternRenderState;
import net.minecraft.client.renderer.blockentity.state.ShulkerBoxRenderState;
import net.minecraft.client.renderer.blockentity.state.SkullBlockRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.UvMapping;

import java.util.function.Predicate;

public final class WetBlockEntityModels {
    public static final String BATCH = "orbitvisual/wet_block_entity";
    private static final ScopedValue<Predicate<UvMapping>> SURFACE = ScopedValue.newInstance();
    private static final ScopedValue.Carrier PLACED_MODEL = ScopedValue.where(SURFACE, uv -> true);
    private static final ScopedValue.Carrier CONDUIT_SHELL = ScopedValue.where(SURFACE, uv -> {
        if (!(uv instanceof TextureAtlasSprite sprite)) return false;
        var id = sprite.contents().name();
        return id.equals(ConduitRenderer.SHELL_TEXTURE.texture()) || id.equals(ConduitRenderer.ACTIVE_SHELL_TEXTURE.texture());
    });

    private WetBlockEntityModels() {}

    public interface Variant {
        RenderType orbitvisual$wetBlockVariant();
    }

    public static void submit(BlockEntityRenderState state, Runnable draw) {
        if (!WetWorldRenderer.enabledForFrame()) {
            draw.run();
        } else if (state instanceof ConduitRenderState) {
            CONDUIT_SHELL.run(draw);
        } else if (state instanceof ChestRenderState || state instanceof ShulkerBoxRenderState
                || state instanceof BannerRenderState || state instanceof BellRenderState || state instanceof DecoratedPotRenderState
                || state instanceof CopperGolemStatueRenderState || state instanceof SkullBlockRenderState
                || state instanceof EnchantTableRenderState || state instanceof LecternRenderState) {
            PLACED_MODEL.run(draw);
        } else {
            draw.run();
        }
    }

    public static RenderType batch(RenderType type, UvMapping uv) {
        return SURFACE.isBound() && SURFACE.get().test(uv) ? ((Variant) type).orbitvisual$wetBlockVariant() : type;
    }
}
