package dev.orbitvisual.mixin;

import dev.orbitvisual.module.WetBlockEntityModels;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(RenderType.class)
abstract class WetRenderTypeMixin implements WetBlockEntityModels.Variant {
    @Shadow @Final private RenderSetup state;
    @Unique private RenderType orbitvisual$wetVariant;

    @Shadow static RenderType create(String name, RenderSetup state) { throw new AssertionError(); }

    @Override public RenderType orbitvisual$wetBlockVariant() {
        if (orbitvisual$wetVariant == null) orbitvisual$wetVariant = create(WetBlockEntityModels.BATCH, state);
        return orbitvisual$wetVariant;
    }
}
