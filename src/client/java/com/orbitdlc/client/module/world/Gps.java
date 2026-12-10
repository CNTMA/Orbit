package com.orbitdlc.client.module.world;

import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.ui.OrbitButton;
import com.orbitdlc.client.ui.OrbitTheme;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * .gps x y z (or .gps x z) puts an arrow around the crosshair that points at the point, with the distance under it.
 * .gps stop removes it. The arrow stays when the point is reached and is hidden in other dimensions.
 */
public final class Gps {
    public static final Gps INSTANCE = new Gps();

    private static final Identifier POINTER = OrbitDLC.id("pointer.png"); // drawn with the tip pointing up
    private static final int RADIUS = 40;
    private static final int HALF = 8;

    private boolean active;
    private boolean hasY;
    private double gx, gy, gz;
    private ResourceKey<Level> dimension;

    private Gps() {
    }

    /** Call once from the client initializer. */
    public void register() {
        HudElementRegistry.addLast(OrbitDLC.id("gps"), (graphics, delta) -> render(graphics, delta));
    }

    /** Called from the sendChat mixin. Returns true if the message was a .gps command (do not send it). */
    public boolean handleChat(String message) {
        if (message == null) {
            return false;
        }
        String text = message.strip();
        String lower = text.toLowerCase(Locale.ROOT);
        if (!lower.equals(".gps") && !lower.startsWith(".gps ")) {
            return false;
        }
        String[] args = text.split("\\s+");
        Minecraft mc = Minecraft.getInstance();
        if (args.length == 2 && args[1].equalsIgnoreCase("stop")) {
            active = false;
            reply("Выключено.");
        } else if ((args.length == 3 || args.length == 4) && mc.level != null) {
            try {
                gx = Double.parseDouble(args[1]);
                hasY = args.length == 4;
                gy = hasY ? Double.parseDouble(args[2]) : 0;
                gz = Double.parseDouble(args[args.length - 1]);
                dimension = mc.level.dimension();
                active = true;
                reply("Указатель на " + args[1] + (hasY ? " " + args[2] : "") + " " + args[args.length - 1] + ".");
            } catch (NumberFormatException bad) {
                reply("Координаты должны быть числами. Пример: .gps 100 64 -200");
            }
        } else {
            reply("Использование: .gps <x> <y> <z>, .gps <x> <z> или .gps stop");
        }
        return true;
    }

    private void render(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Entity camera = mc.getCameraEntity();
        if (!active || camera == null || mc.level == null || !mc.level.dimension().equals(dimension)) {
            return;
        }
        float pt = delta.getGameTimeDeltaPartialTick(false);
        Vec3 eye = camera.getEyePosition(pt);
        double dx = gx - eye.x, dy = gy - eye.y, dz = gz - eye.z;
        double distance = hasY ? Math.sqrt(dx * dx + dy * dy + dz * dz) : Math.sqrt(dx * dx + dz * dz);

        // 0 = the point is straight ahead, positive = to the right
        float targetYaw = (float) (Mth.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f;
        float relative = Mth.wrapDegrees(targetYaw - camera.getViewYRot(pt));
        double rad = Math.toRadians(relative);

        int cx = graphics.guiWidth() / 2;
        int cy = graphics.guiHeight() / 2;
        float px = cx + (float) (Math.sin(rad) * RADIUS);
        float py = cy - (float) (Math.cos(rad) * RADIUS);

        graphics.pose().pushMatrix();
        graphics.pose().translate(px, py);
        graphics.pose().rotate((float) rad); // if it turns the wrong way on your screen, negate this
        graphics.blit(POINTER, -HALF, -HALF, HALF, HALF, 0f, 1f, 0f, 1f);
        graphics.pose().popMatrix();

        graphics.centeredText(mc.font, Component.literal(Math.round(distance) + " m").setStyle(OrbitButton.CLICK_GUI_TYPE), cx, cy + RADIUS + HALF + 4,
                OrbitTheme.foreground());
    }

    private static void reply(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.sendSystemMessage(Component.literal("[GPS] " + text));
        }
    }
}