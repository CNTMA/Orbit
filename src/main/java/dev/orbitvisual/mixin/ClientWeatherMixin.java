package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.orbitvisual.module.AmbienceModule.Weather;
import dev.orbitvisual.module.AmbienceView;
import dev.orbitvisual.module.RainRenderer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.class)
abstract class ClientWeatherMixin {
    @WrapMethod(method = "tickWeatherEffects")
    private void orbitvisual$weatherEffects(Operation<Void> original) {
        AmbienceView.render((ClientLevel) (Object) this, original::call);
    }

    @WrapWithCondition(method = "tickWeatherEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private boolean orbitvisual$vanillaSplashes(ClientLevel level, ParticleOptions particle, double x, double y, double z,
                                               double vx, double vy, double vz) {
        return particle != ParticleTypes.RAIN || !RainRenderer.enabled();
    }

    @Inject(method = "getPrecipitationAt", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$precipitation(BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> cir) {
        Weather weather = AmbienceView.weather();
        ClientLevel level = (ClientLevel) (Object) this;
        if (weather != Weather.WORLD && level.canHaveWeather()) {
            var chunk = level.getChunkSource().getChunk(SectionPos.blockToSectionCoord(pos.getX()),
                    SectionPos.blockToSectionCoord(pos.getZ()), ChunkStatus.FULL, false);
            if (chunk != null) cir.setReturnValue(weather.precipitation);
        }
    }
}
