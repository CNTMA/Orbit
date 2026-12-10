package dev.orbitvisual.mixin;

import dev.orbitvisual.module.AmbienceModule.Weather;
import dev.orbitvisual.module.AmbienceView;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
abstract class LevelWeatherMixin {
    @Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$rain(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (!((Object) this instanceof ClientLevel level)) return;
        Weather weather = AmbienceView.weather();
        if (weather != Weather.WORLD && level.canHaveWeather()) cir.setReturnValue(weather.rain);
    }

    @Inject(method = "getThunderLevel", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$thunder(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (!((Object) this instanceof ClientLevel level)) return;
        Weather weather = AmbienceView.weather();
        if (weather != Weather.WORLD && level.canHaveWeather()) cir.setReturnValue(weather.thunder);
    }
}
