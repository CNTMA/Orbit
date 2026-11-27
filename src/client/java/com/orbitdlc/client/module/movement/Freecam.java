package com.orbitdlc.client.module.movement;

import com.google.gson.JsonObject;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;
import com.orbitdlc.client.module.util.InputLock;



/**
 * Free camera. The real player stands still (its input is replaced by an empty one),
 * the view is moved by a fake client-side entity that is never added to the world,
 * so it flies through blocks. Turns off when the player takes damage.
 *
 * Mouse look does not depend on any mixin: whenever the camera asks the fake entity for its
 * rotation (every frame), the rotation the mouse gave to the real player is moved to the camera
 * and the player are put back to the locked rotation.
 */
public final class Freecam extends Module {
    public static final Freecam INSTANCE = new Freecam();

    /** Camera speed in percent: 100 = 1 block per tick. */
    private int speed = 150;

    private CameraEntity camera;
    private LocalPlayer owner;
    private float lastHealth;

    /** The rotation the real player must keep while freecam is on. */
    private float lockYaw;
    private float lockPitch;

    private Freecam() {
        super("freecam", Category.MOVEMENT);
    }

    @Override
    public String description() {
        return "Free camera: the view flies through blocks while your player stands still.";
    }

    /** True while the free camera is really running. Used by the mixin that blocks clicks. */
    public boolean isActive() {
        return isEnabled() && camera != null;
    }

    /** Call from the same tick loop as AutoTool.tick(). */
    public void tick(Minecraft mc) {
        if (!isEnabled()) {
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || !player.isAlive() || (owner != null && owner != player)) {
            setEnabled(false);
            return;
        }
        if (camera == null) {
            start(mc);
            if (camera == null) {
                return;
            }
        }

        // Any damage turns freecam off (hurtTime also covers absorbed hits).
        float health = player.getHealth();
        if (player.hurtTime > 0 || health < lastHealth) {
            setEnabled(false);
            return;
        }
        lastHealth = health;

        consumePlayerTurn();

        // Previous position for smooth interpolation between ticks.
        camera.xo = camera.getX();
        camera.yo = camera.getY();
        camera.zo = camera.getZ();

        double forward = (mc.options.keyUp.isDown() ? 1 : 0) - (mc.options.keyDown.isDown() ? 1 : 0);
        double strafe = (mc.options.keyRight.isDown() ? 1 : 0) - (mc.options.keyLeft.isDown() ? 1 : 0);
        double vertical = (mc.options.keyJump.isDown() ? 1 : 0) - (mc.options.keyShift.isDown() ? 1 : 0);

        double yaw = Math.toRadians(camera.camYaw);
        double pitch = Math.toRadians(camera.camPitch);
        double lookX = -Math.sin(yaw) * Math.cos(pitch);
        double lookY = -Math.sin(pitch);
        double lookZ = Math.cos(yaw) * Math.cos(pitch);
        double rightX = -Math.cos(yaw);
        double rightZ = -Math.sin(yaw);

        double dx = lookX * forward + rightX * strafe;
        double dy = lookY * forward + vertical;
        double dz = lookZ * forward + rightZ * strafe;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1.0E-6) {
            return;
        }
        double scale = (speed / 100.0) / length;
        camera.setPos(camera.getX() + dx * scale, camera.getY() + dy * scale, camera.getZ() + dz * scale);
    }

    /**
     * Moves the rotation that the mouse gave to the real player over to the camera and puts the
     * player back to the locked rotation, so the server never sees the player turning.
     */
    private void consumePlayerTurn() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (camera == null || player == null || player != owner) {
            return;
        }
        float dYaw = player.getYRot() - lockYaw;
        float dPitch = player.getXRot() - lockPitch;
        if (dYaw == 0.0F && dPitch == 0.0F) {
            return;
        }
        camera.rotate(dYaw, dPitch);
        player.setYRot(lockYaw);
        player.setXRot(lockPitch);
        player.yRotO = lockYaw;
        player.xRotO = lockPitch;
    }

    /**
     * Optional: called from the Entity. turn mixin. If that mixin is active, the mouse turns the
     * camera directly. Returns true if the original call must be cancelled.
     */
    public boolean handleTurn(Entity entity, double yawDelta, double pitchDelta) {
        if (!isEnabled() || camera == null || entity != Minecraft.getInstance().player) {
            return false;
        }
        camera.rotate((float) yawDelta * 0.15F, (float) pitchDelta * 0.15F);
        return true;
    }

    private void start(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        CameraEntity entity = new CameraEntity(this, mc.level, player.getX(), player.getY(), player.getZ());
        double x = player.getX();
        double y = player.getEyeY() - entity.getEyeHeight();
        double z = player.getZ();
        entity.setPos(x, y, z);
        entity.xo = x;
        entity.yo = y;
        entity.zo = z;
        entity.camYaw = player.getYRot();
        entity.camPitch = player.getXRot();
        entity.apply();

        owner = player;
        InputLock.acquire(player); // empty input: the player stands still
        lastHealth = player.getHealth();
        lockYaw = player.getYRot();
        lockPitch = player.getXRot();
        camera = entity;
        mc.setCameraEntity(entity);
    }

    private void stop() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player == owner) {
            InputLock.release(mc.player);
            if (camera != null) {
                mc.setCameraEntity(mc.player);
            }
        }
        camera = null;
        owner = null;
    }

    @Override
    protected void onEnable() {
        start(Minecraft.getInstance());
    }

    @Override
    protected void onDisable() {
        stop();
    }

    @Override
    public JsonObject saveSettings() {
        JsonObject settings = new JsonObject();
        settings.addProperty("speed", speed);
        return settings;
    }

    @Override
    public void loadSettings(JsonObject settings) {
        speed = settings.has("speed") ? Math.clamp(settings.get("speed").getAsInt(), 50, 500) : 150;
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("Freecam", parent) {
            @Override
            protected void init() {
                slider("Speed", "%", 0, 50, 500, () -> speed, value -> speed = value);
            }
        };
    }

    /** The fake camera entity. It has its own rotation and takes the mouse turn from the player. */
    private static final class CameraEntity extends ArmorStand {
        private final Freecam module;
        float camYaw;
        float camPitch;

        CameraEntity(Freecam module, Level level, double x, double y, double z) {
            super(level, x, y, z);
            this.module = module;
        }

        void rotate(float dYaw, float dPitch) {
            camYaw += dYaw;
            camPitch = Math.clamp(camPitch + dPitch, -90.0F, 90.0F);
            apply();
        }

        void apply() {
            setYRot(camYaw);
            setXRot(camPitch);
            yRotO = camYaw;
            xRotO = camPitch;
        }

        // The camera asks for the rotation every frame: take the mouse turn from the player first.
        @Override
        public float getViewYRot(float partialTicks) {
            module.consumePlayerTurn();
            return camYaw;
        }

        @Override
        public float getViewXRot(float partialTicks) {
            module.consumePlayerTurn();
            return camPitch;
        }
    }
}
