package com.orbitdlc.client;

import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;

/**
 * Lets several modules (Freecam, AirStuck) freeze the player's input at the same time.
 * The first module to acquire the lock swaps in an empty input and remembers the real one;
 * the real input comes back only when the last module releases the lock.
 */
final class InputLock {
    private static int users;
    private static LocalPlayer owner;
    private static ClientInput original;

    private InputLock() {
    }

    static void acquire(LocalPlayer player) {
        if (users > 0 && owner != player) {
            // The old player is gone (respawn, new world): forget the stale lock.
            users = 0;
            owner = null;
            original = null;
        }
        if (users == 0) {
            owner = player;
            original = player.input;
            player.input = new ClientInput(); // empty input: the player stands still
        }
        users++;
    }

    static void release(LocalPlayer player) {
        if (users == 0 || owner != player) {
            return;
        }
        users--;
        if (users == 0) {
            if (original != null) {
                player.input = original;
            }
            owner = null;
            original = null;
        }
    }
}
