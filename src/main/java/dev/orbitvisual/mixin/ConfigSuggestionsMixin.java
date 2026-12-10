package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.brigadier.CommandDispatcher;
import dev.orbitvisual.ConfigCommands;
import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CommandSuggestions.class)
abstract class ConfigSuggestionsMixin {
    @Shadow @Final private Screen screen;
    @Shadow @Final private EditBox input;

    @Unique private boolean orbitvisual$configInput() {
        return screen instanceof ChatScreen && ConfigCommands.suggests(input.getValue());
    }

    @ModifyExpressionValue(method = "updateCommandInfo", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/components/CommandSuggestions;commandsOnly:Z"))
    private boolean orbitvisual$parseConfig(boolean commandsOnly) {
        return commandsOnly || orbitvisual$configInput();
    }

    @ModifyExpressionValue(method = {"updateCommandInfo", "fillNodeUsage"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;getCommands()Lcom/mojang/brigadier/CommandDispatcher;"))
    private CommandDispatcher<ClientSuggestionProvider> orbitvisual$configDispatcher(CommandDispatcher<ClientSuggestionProvider> vanilla) {
        return orbitvisual$configInput() ? OrbitVisual.configCommands().dispatcher() : vanilla;
    }

    @Inject(method = "hasAllowedInput", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$allowLocalInput(CallbackInfoReturnable<Boolean> cir) {
        if (screen instanceof ChatScreen && ConfigCommands.matches(input.getValue())) cir.setReturnValue(true);
    }
}
