package dev.orbitvisual.mixin;

import dev.orbitvisual.module.AmbienceModule;
import dev.orbitvisual.module.AmbienceView;
import dev.orbitvisual.module.OverworldClockAccess;
import net.minecraft.client.ClientClockManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientClockManager.ClientClockInstance.class)
abstract class ClientClockInstanceMixin implements OverworldClockAccess {
    @Unique private boolean orbitvisual$overworld;

    @Override
    public void orbitvisual$markOverworld() {
        orbitvisual$overworld = true;
    }

    @Inject(method = "totalTicks", at = @At("RETURN"), cancellable = true)
    private void orbitvisual$time(CallbackInfoReturnable<Long> cir) {
        AmbienceModule module = AmbienceView.active();
        if (orbitvisual$overworld && module != null && module.overrideTime()) {
            long now = cir.getReturnValueJ();
            cir.setReturnValue(now - Math.floorMod(now, AmbienceModule.TICKS_PER_DAY) + module.dayTicks());
        }
    }

    @Inject(method = "partialTick", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$partialTick(CallbackInfoReturnable<Float> cir) {
        AmbienceModule module = AmbienceView.active();
        if (orbitvisual$overworld && module != null && module.overrideTime()) cir.setReturnValue(0f);
    }
}
