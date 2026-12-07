package com.orbitdlc.client.mixin;

import com.orbitdlc.client.module.world.Macros;
import com.orbitdlc.client.module.world.ModuleBinds;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.orbitdlc.client.module.world.AutoGo;

@Mixin(Minecraft.class)
public abstract class MinecraftBindsMixin {

    /** Checks the bound keys once per client tick. */
    @Inject(method = "tick", at = @At("TAIL"))
    private void orbit$bindsTick(CallbackInfo ci) {
        ModuleBinds.INSTANCE.tick((Minecraft) (Object) this);
        Macros.INSTANCE.tick((Minecraft) (Object) this);
        AutoGo.INSTANCE.tick((Minecraft) (Object) this);
    }
}
