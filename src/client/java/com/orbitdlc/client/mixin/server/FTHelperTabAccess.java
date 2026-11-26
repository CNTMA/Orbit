package com.orbitdlc.client.mixin.server;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerTabOverlay.class)
public interface FTHelperTabAccess {
    @Accessor("header")
    Component orbitdlc$header();
}
