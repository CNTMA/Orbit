package com.orbitdlc.client.mixin.combat;

import com.orbitdlc.client.module.visual.KillCorpseState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
abstract class KillCorpseStateMixin implements KillCorpseState {
    @Unique private boolean orbitdlc$killCorpse;
    @Override public boolean orbitdlc$isKillCorpse() { return orbitdlc$killCorpse; }
    @Override public void orbitdlc$setKillCorpse(boolean replaced) { orbitdlc$killCorpse = replaced; }
}