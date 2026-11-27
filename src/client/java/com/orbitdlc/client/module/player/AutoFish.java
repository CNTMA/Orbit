package com.orbitdlc.client.module.player;

import com.google.gson.JsonObject;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;


/**
 * Automatic fishing. When a fish bites, the server plays the bobber splash sound at the hook:
 * the client sees that sound packet (through the mixin), waits a few ticks, reels in and, if
 * "Recast" is on, casts again after a short delay. A fishing rod must be in a hand.
 */
public final class AutoFish extends Module {
    public static final AutoFish INSTANCE = new AutoFish();

    private static final String SPLASH_SOUND = "minecraft:entity.fishing_bobber.splash";

    /** Ticks between the bite and reeling in (20 ticks = 1 second). */
    private int reelDelay = 2;
    /** Ticks between reeling in and the next cast. */
    private int recastDelay = 15;
    private boolean recast = true;

    private boolean bite;
    private int reelWait = -1;
    private int recastWait = -1;

    private AutoFish() {
        super("auto_fish", Category.PLAYER);
    }

    @Override
    public String description() {
        return "Reels in when a fish bites and casts again.";
    }

    /**
     * Called from the sound packet mixin. Remembers a bite when the splash sound
     * comes from our own hook.
     */
    public void onSound(ClientboundSoundPacket packet) {
        if (!isEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // The packet handler also runs once on the network thread: only react on the game thread.
        if (!mc.isSameThread() || mc.player == null) {
            return;
        }
        var hook = mc.player.fishing;
        if (hook == null) {
            return;
        }
        if (!SPLASH_SOUND.equals(packet.getSound().value().location().toString())) {
            return;
        }
        // Other players' hooks make the same sound: only take it if it is at our hook.
        if (hook.distanceToSqr(packet.getX(), packet.getY(), packet.getZ()) > 4.0) {
            return;
        }
        bite = true;
    }

    /** Call from the same tick loop as Freecam.tick(). */
    public void tick(Minecraft mc) {
        if (!isEnabled()) {
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null) {
            reset();
            return;
        }
        InteractionHand hand = rodHand(player);
        if (hand == null) {
            reset();
            return;
        }
        var hook = player.fishing;

        if (hook == null) {
            bite = false; // a bite only counts while the hook is in the water
        } else if (bite && reelWait < 0) {
            bite = false;
            reelWait = reelDelay;
        }

        if (reelWait >= 0) {
            if (reelWait == 0) {
                reelWait = -1;
                useRod(mc, player, hand);
                recastWait = recast ? recastDelay : -1;
            } else {
                reelWait--;
            }
            return;
        }

        // Cast again once the hook is gone.
        if (recastWait >= 0 && hook == null) {
            if (recastWait == 0) {
                recastWait = -1;
                useRod(mc, player, hand);
            } else {
                recastWait--;
            }
        }
    }

    private static InteractionHand rodHand(LocalPlayer player) {
        if (player.getMainHandItem().is(Items.FISHING_ROD)) {
            return InteractionHand.MAIN_HAND;
        }
        if (player.getOffhandItem().is(Items.FISHING_ROD)) {
            return InteractionHand.OFF_HAND;
        }
        return null;
    }

    private static void useRod(Minecraft mc, LocalPlayer player, InteractionHand hand) {
        // The use packet is enough to cast and reel in (no arm swing animation).
        mc.gameMode.useItem(player, hand);
    }

    private void reset() {
        bite = false;
        reelWait = -1;
        recastWait = -1;
    }

    @Override
    protected void onEnable() {
        reset();
    }

    @Override
    protected void onDisable() {
        reset();
    }

    @Override
    public JsonObject saveSettings() {
        JsonObject settings = new JsonObject();
        settings.addProperty("reelDelay", reelDelay);
        settings.addProperty("recastDelay", recastDelay);
        settings.addProperty("recast", recast);
        return settings;
    }

    @Override
    public void loadSettings(JsonObject settings) {
        reelDelay = settings.has("reelDelay") ? Math.clamp(settings.get("reelDelay").getAsInt(), 0, 10) : 2;
        recastDelay = settings.has("recastDelay") ? Math.clamp(settings.get("recastDelay").getAsInt(), 5, 40) : 15;
        recast = !settings.has("recast") || settings.get("recast").getAsBoolean();
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("Auto Fish", parent) {
            @Override
            protected void init() {
                slider("Reel delay", " t", 0, 0, 10, () -> reelDelay, value -> reelDelay = value);
                slider("Recast delay", " t", 24, 5, 40, () -> recastDelay, value -> recastDelay = value);
                toggleAt("Recast", 48, () -> recast, () -> recast = !recast);
            }
        };
    }
}
