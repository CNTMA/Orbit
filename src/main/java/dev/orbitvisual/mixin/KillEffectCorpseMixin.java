package dev.orbitvisual.mixin;

import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
abstract class KillEffectCorpseMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$hideReplacedCorpse(Entity entity, Frustum frustum, double x, double y, double z,
                                              float partial, CallbackInfoReturnable<Boolean> result) {
        var module = OrbitVisual.killEffect();
        if (module != null && entity instanceof LivingEntity living && module.replaces(living)) result.setReturnValue(false);
    }
}
