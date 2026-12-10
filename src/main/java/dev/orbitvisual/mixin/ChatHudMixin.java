package dev.orbitvisual.mixin;

import dev.orbitvisual.ConfigCommands;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.gui.HudStudioButton;
import dev.orbitvisual.gui.HudStudioScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
abstract class ChatHudMixin extends Screen {
    @Shadow protected EditBox input;
    @Shadow protected boolean isDraft;
    @Shadow private int historyPos;
    @Shadow private CommandSuggestions commandSuggestions;
    @Unique private HudStudioButton orbitvisual$studio;
    @Unique private String orbitvisual$savedText;
    @Unique private int orbitvisual$cursor, orbitvisual$anchor, orbitvisual$history;
    @Unique private boolean orbitvisual$draft, orbitvisual$suggestions;

    protected ChatHudMixin(Component title) { super(title); }

    @Shadow public abstract String normalizeChatMessage(String text);

    @Inject(method = "handleChatInput", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$localConfig(String text, boolean addToHistory, CallbackInfo ci) {
        String input = normalizeChatMessage(text);
        if (!ConfigCommands.matches(input)) return;
        ci.cancel();
        if (addToHistory) minecraft.gui.hud.getChat().addRecentChat(input);
        OrbitVisual.configCommands().execute(input, minecraft.player.connection.getSuggestionsProvider());
    }

    @Inject(method = "init()V", at = @At("TAIL"))
    private void orbitvisual$addStudio(CallbackInfo ci) {
        orbitvisual$studio = addRenderableWidget(new HudStudioButton(this::orbitvisual$openStudio));
        if (orbitvisual$savedText != null) {
            if (!input.getValue().equals(orbitvisual$savedText)) input.setValue(orbitvisual$savedText);
            input.setCursorPosition(orbitvisual$cursor);
            input.setHighlightPos(orbitvisual$anchor);
            historyPos = orbitvisual$history;
            isDraft = orbitvisual$draft;
            commandSuggestions.setAllowSuggestions(orbitvisual$suggestions);
            commandSuggestions.updateCommandInfo();
            orbitvisual$savedText = null;
        }
        orbitvisual$arrangeStudio();
    }

    @Unique private void orbitvisual$openStudio() {
        orbitvisual$savedText = input.getValue();
        orbitvisual$cursor = input.getCursorPosition();
        orbitvisual$anchor = ((EditBoxSelectionAccess) input).orbitvisual$selectionAnchor();
        orbitvisual$history = historyPos;
        orbitvisual$draft = isDraft;
        orbitvisual$suggestions = commandSuggestions.isVisible();
        minecraft.gui.setScreen(new HudStudioScreen(this));
    }

    @Unique private void orbitvisual$arrangeStudio() {
        boolean occupied = commandSuggestions.isVisible() || input.getValue().startsWith("/")
                || minecraft.player != null && minecraft.player.chatAbilities().hasAnyRestrictions();
        orbitvisual$studio.arrange(this, input, occupied);
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void orbitvisual$layoutStudio(GuiGraphicsExtractor graphics, int mx, int my, float delta, CallbackInfo ci) {
        orbitvisual$arrangeStudio();
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"))
    private void orbitvisual$layoutBeforeClick(MouseButtonEvent event, boolean twice, CallbackInfoReturnable<Boolean> cir) {
        orbitvisual$arrangeStudio();
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$focusStudio(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (!event.isCycleFocus() || event.hasAltDown() || event.hasControlDown()) return;
        if (getFocused() == orbitvisual$studio) {
            setFocused(input);
            cir.setReturnValue(true);
        } else if (getFocused() == input && !commandSuggestions.isVisible()
                && (input.getValue().isEmpty() || event.hasShiftDown())) {
            input.setCanLoseFocus(true);
            setFocused(orbitvisual$studio);
            input.setCanLoseFocus(false);
            cir.setReturnValue(true);
        }
    }
}
