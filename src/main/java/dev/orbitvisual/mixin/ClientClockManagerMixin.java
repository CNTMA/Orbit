package dev.orbitvisual.mixin;

import dev.orbitvisual.module.OverworldClockAccess;
import net.minecraft.client.ClientClockManager;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientClockManager.class)
abstract class ClientClockManagerMixin {
    @Inject(method = "getInstance(Lnet/minecraft/core/Holder;)Lnet/minecraft/client/ClientClockManager$ClientClockInstance;",
            at = @At("RETURN"))
    private void orbitvisual$markOverworldClock(Holder<WorldClock> clock, CallbackInfoReturnable<ClientClockManager.ClientClockInstance> cir) {
        if (clock.is(WorldClocks.OVERWORLD)) {
            ((OverworldClockAccess) cir.getReturnValue()).orbitvisual$markOverworld();
        }
    }
}
