package dev.orbitvisual.hmi;

import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;

/** Separate timelines allow the scripts to finish a movement while the other hand starts one. */
public final class HmiSwing {
    public interface Access {
        HmiSwing orbitvisual$hmiSwing(boolean create);
    }

    private static final class Hand {
        int ticks;
        boolean moving, event, interact;
        float current, previous;

        void tick(int duration) {
            previous = current;
            if (!moving) {
                interact = false;
                ticks = 0;
            } else if (++ticks >= duration) {
                ticks = 0;
                moving = false;
            }
            current = (float) ticks / duration;
        }

        float interpolate(float partialTick) {
            float delta = current - previous;
            return previous + (delta < 0 ? delta + 1 : delta) * partialTick;
        }
    }

    private final Hand main = new Hand();
    private final Hand off = new Hand();
    private int count;
    private boolean breaking;

    public static boolean enabled() {
        var module = OrbitVisual.holdMyItems();
        return module != null && module.enabled();
    }

    private static HmiSwing state(LocalPlayer player, boolean create) {
        return player == null ? null : ((Access) player).orbitvisual$hmiSwing(create);
    }

    public static int count(LocalPlayer player) {
        var swing = state(player, false);
        return swing == null ? 0 : swing.count;
    }

    public static boolean blockBreaking(LocalPlayer player) {
        var swing = state(player, false);
        return swing != null && swing.breaking;
    }

    public static boolean event(LocalPlayer player, boolean mainHand) {
        var swing = state(player, false);
        return swing != null && (mainHand ? swing.main : swing.off).event;
    }

    public static boolean interact(LocalPlayer player, boolean mainHand) {
        var swing = state(player, false);
        return swing != null && (mainHand ? swing.main : swing.off).interact;
    }

    public static float progress(LocalPlayer player, boolean mainHand, float partialTick) {
        var swing = state(player, false);
        return swing == null ? 0 : (mainHand ? swing.main : swing.off).interpolate(partialTick);
    }

    public static void onAction(LocalPlayer player, InteractionHand side, boolean interact) {
        if (player == null || !enabled()) return;
        var swing = state(player, true);
        Hand hand = side == InteractionHand.MAIN_HAND ? swing.main : swing.off;
        hand.moving = true;
        hand.ticks = 0;
        hand.event = !hand.event;
        hand.interact = interact;
        if (side == InteractionHand.MAIN_HAND) {
            ++swing.count;
            swing.markBreaking();
        }
    }

    public void onSwing(LocalPlayer player, InteractionHand side) {
        Hand hand = side == InteractionHand.MAIN_HAND ? main : off;
        int duration = HmiGameApi.swingDuration(player.getItemInHand(side));
        if (!hand.moving || hand.ticks >= duration / 2 || hand.ticks < 0) {
            hand.ticks = -1;
            hand.moving = true;
            if (side == InteractionHand.MAIN_HAND) markBreaking();
        }
    }

    private void markBreaking() {
        var gameMode = Minecraft.getInstance().gameMode;
        if (gameMode != null && gameMode.isDestroying()) breaking = true;
    }

    public void tick(LocalPlayer player) {
        if (!main.moving) breaking = false;
        main.tick(HmiGameApi.swingDuration(player.getMainHandItem()));
        off.tick(HmiGameApi.swingDuration(player.getOffhandItem()));
    }
}
