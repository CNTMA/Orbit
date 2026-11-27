package com.orbitdlc.client.module.movement;

import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;


/**
 * Removes fall damage. While falling, every time the fall distance passes 2 blocks the client
 * tells the server "I am on the ground". The server then resets its own fall distance, so it
 * never reaches the 3 blocks where damage starts.
 */
public final class NoFall extends Module {
    public static final NoFall INSTANCE = new NoFall();

    /** Damage starts above 3 blocks, so we reset a bit earlier. */
    private static final double TRIGGER_DISTANCE = 2.0;

    private NoFall() {
        super("nofall", Category.MOVEMENT);
    }

    @Override
    public String description() {
        return "Removes fall damage.";
    }

    /** Call from the same tick loop as Freecam.tick(). */
    public void tick(Minecraft mc) {
        if (!isEnabled()) {
            return;
        }
        LocalPlayer player = mc.player;
        ClientPacketListener connection = mc.getConnection();
        if (player == null || connection == null) {
            return;
        }
        // No fall damage in these cases anyway.
        if (player.getAbilities().flying || player.isFallFlying() || player.isInWater() || player.isPassenger()) {
            return;
        }
        if (player.fallDistance > TRIGGER_DISTANCE) {
            connection.send(new ServerboundMovePlayerPacket.StatusOnly(true, player.horizontalCollision));
            player.fallDistance = 0;
        }
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("Sprint", parent) {
            @Override protected void init() {
                // Настроек нет, но метод нужен для работы правого клика
            }
        };
    }
}
