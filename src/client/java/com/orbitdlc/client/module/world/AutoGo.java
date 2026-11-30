package com.orbitdlc.client.module.world;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.pathing.goals.GoalBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

import java.util.List;
import java.util.Locale;

/**
 * .go x y z / .go x z / .go stop. On land Baritone walks; when the player is swimming and a boat is in the hotbar,
 * the boat is placed and sailed towards the goal, and on reaching a shore Baritone takes over again.
 */
public final class AutoGo {
    public static final AutoGo INSTANCE = new AutoGo();

    private enum State { OFF, LAND, PLACE, MOUNT, SAIL, DISMOUNT }

    private State state = State.OFF;
    private int gx, gy, gz;
    private boolean anyY;
    private int ticks, swimTicks, stuckTicks, retries;
    private double lastX, lastZ;

    private AutoGo() {
    }

    // ------------------------------------------------------------------ chat command

    /** Called from the sendChat mixin. Returns true if the message was a .go command (do not send it). */
    public boolean handleChat(String message) {
        if (message == null) {
            return false;
        }
        String text = message.strip();
        String lower = text.toLowerCase(Locale.ROOT);
        if (!lower.equals(".go") && !lower.startsWith(".go ")) {
            return false;
        }
        String[] args = text.split("\\s+");
        if (args.length == 2 && args[1].equalsIgnoreCase("stop")) {
            stop();
            reply("Остановлено.");
        } else if (args.length == 3 || args.length == 4) {
            try {
                if (args.length == 4) {
                    start(Integer.parseInt(args[1]), Integer.parseInt(args[2]), Integer.parseInt(args[3]), false);
                } else {
                    start(Integer.parseInt(args[1]), 0, Integer.parseInt(args[2]), true);
                }
            } catch (NumberFormatException bad) {
                reply("Координаты должны быть целыми числами. Пример: .go 100 64 -200");
            }
        } else {
            reply("Использование: .go <x> <y> <z>, .go <x> <z> или .go stop");
        }
        return true;
    }

    private void start(int x, int y, int z, boolean withoutY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        gx = x;
        gy = y;
        gz = z;
        anyY = withoutY;
        retries = 0;
        enterLand();
        reply("Иду к " + x + (withoutY ? "" : " " + y) + " " + z + ".");
    }

    public void stop() {
        if (state == State.OFF) {
            return;
        }
        state = State.OFF;
        releaseKeys();
        try {
            baritone().getPathingBehavior().cancelEverything();
        } catch (RuntimeException | LinkageError ignored) {
            // Baritone is not available: nothing to cancel
        }
    }

    // ------------------------------------------------------------------ tick

    /** Called once per client tick from the Minecraft tick mixin. */
    public void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (state == State.OFF) {
            return;
        }
        if (p == null || mc.level == null || mc.gameMode == null) {
            state = State.OFF;
            return;
        }
        double dx = gx + 0.5 - p.getX(), dz = gz + 0.5 - p.getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 2.0 && (anyY || Math.abs(gy - p.getY()) <= 3.0)) {
            stop();
            reply("Пришёл.");
            return;
        }
        ticks++;
        switch (state) {
            case LAND -> land(mc, p);
            case PLACE -> place(mc, p, dx, dz);
            case MOUNT -> mount(mc, p);
            case SAIL -> sail(mc, p, dx, dz, flat);
            case DISMOUNT -> dismount(mc, p);
            default -> {
            }
        }
    }

    private void land(Minecraft mc, LocalPlayer p) {
        // swimming for a second with a boat in the hotbar: use the boat instead of swimming
        swimTicks = p.isInWater() && !p.onGround() && p.getVehicle() == null ? swimTicks + 1 : 0;
        if (swimTicks >= 20 && boatSlot(p) >= 0) {
            baritoneCancel();
            state = State.PLACE;
            ticks = 0;
            return;
        }
        if (p.getVehicle() != null) { // already sitting in something: leave it, Baritone cannot walk from a vehicle
            mc.options.keyShift.setDown(true);
            return;
        }
        mc.options.keyShift.setDown(false);
        // Baritone gives up on a goal now and then; start it again every few seconds
        if (ticks % 40 == 1 && !baritone().getPathingBehavior().isPathing()) {
            if (retries++ > 20) {
                stop();
                reply("Baritone не смог проложить путь. Остановлено.");
                return;
            }
            baritone().getCustomGoalProcess().setGoalAndPath(new GoalBlock(gx, anyY ? p.getBlockY() : gy, gz));
        }
    }

    private void place(Minecraft mc, LocalPlayer p, double dx, double dz) {
        int slot = boatSlot(p);
        if (slot < 0 || ticks > 60) {
            enterLand();
            return;
        }
        p.getInventory().setSelectedSlot(slot);
        p.setYRot((float) (Mth.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f);
        p.setXRot(35.0f); // look at the water a few blocks ahead
        if (ticks >= 3) { // let the rotation reach the server first
            mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
            state = State.MOUNT;
            ticks = 0;
        }
    }

    private void mount(Minecraft mc, LocalPlayer p) {
        if (p.getVehicle() != null) {
            state = State.SAIL;
            ticks = 0;
            stuckTicks = 0;
            lastX = p.getX();
            lastZ = p.getZ();
            return;
        }
        if (ticks < 4) { // the server needs a moment to spawn the boat
            return;
        }
        Entity boat = nearestBoat(mc.level, p);
        if (boat != null) {
            mc.gameMode.interact(p, boat, new EntityHitResult(boat), InteractionHand.MAIN_HAND);
        }
        if (ticks > 40) {
            enterLand();
        }
    }

    private void sail(Minecraft mc, LocalPlayer p, double dx, double dz, double flat) {
        Entity boat = p.getVehicle();
        if (boat == null) {
            enterLand();
            return;
        }
        double dirX = dx / flat, dirZ = dz / flat;
        BlockPos ahead = BlockPos.containing(boat.getX() + dirX * 3.0, boat.getY(), boat.getZ() + dirZ * 3.0);
        if (!water(mc.level, ahead) && !water(mc.level, ahead.below())) { // land in front of the boat
            releaseKeys();
            state = State.DISMOUNT;
            ticks = 0;
            return;
        }
        // Baritone drives the boat like it walks (a bit rough, but it works); we only restart its goal
        if (ticks % 40 == 1 && !baritone().getPathingBehavior().isPathing()) {
            baritone().getCustomGoalProcess().setGoalAndPath(new GoalBlock(gx, anyY ? p.getBlockY() : gy, gz));
        }
        if (ticks % 40 == 0) { // the boat has not moved in two seconds: it is stuck
            stuckTicks = Math.hypot(p.getX() - lastX, p.getZ() - lastZ) < 1.0 ? stuckTicks + 1 : 0;
            lastX = p.getX();
            lastZ = p.getZ();
            if (stuckTicks >= 3) {
                releaseKeys();
                state = State.DISMOUNT;
                ticks = 0;
            }
        }
    }

    private void dismount(Minecraft mc, LocalPlayer p) {
        baritoneCancel(); // while Baritone controls the input, our Shift would be ignored
        mc.options.keyShift.setDown(true);
        if (p.getVehicle() == null || ticks > 20) {
            mc.options.keyShift.setDown(false);
            enterLand();
        }
    }

    // ------------------------------------------------------------------ helpers

    private void enterLand() {
        releaseKeys();
        state = State.LAND;
        ticks = 0;
        swimTicks = -40; // cool-down so a failed boat does not trigger again at once
    }

    private static void releaseKeys() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.keyUp.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keyShift.setDown(false);
    }

    private static IBaritone baritone() {
        return BaritoneAPI.getProvider().getPrimaryBaritone();
    }

    private static void baritoneCancel() {
        baritone().getPathingBehavior().cancelEverything();
    }

    private static boolean water(Level level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    private static int boatSlot(LocalPlayer p) {
        for (int i = 0; i < 9; i++) {
            if (p.getInventory().getItem(i).is(ItemTags.BOATS)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isBoat(Entity entity) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
        return id.contains("boat") || id.contains("raft");
    }

    private static Entity nearestBoat(Level level, LocalPlayer p) {
        List<Entity> found = level.getEntities((Entity) null, p.getBoundingBox().inflate(5.0),
                AutoGo::isBoat);
        Entity best = null;
        for (Entity entity : found) {
            if (best == null || entity.distanceToSqr(p) < best.distanceToSqr(p)) {
                best = entity;
            }
        }
        return best;
    }

    private static void reply(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.sendSystemMessage(Component.literal("[AutoGo] " + text));
        }
    }
}