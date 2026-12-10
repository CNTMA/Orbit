package com.orbitdlc.client.module.combat;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.orbitdlc.OrbitDLC;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.module.util.AuraUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import com.orbitdlc.client.ui.ModuleSettings;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.social.OrbitFriends;
import com.orbitdlc.client.module.util.Look;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;


public final class Aura extends Module {
    public static final Aura INSTANCE = new Aura();

    // === Настройки ===
    private String aimMode = "FanTime";
    private boolean targetNoArmor = true;
    private boolean targetHostiles = false;
    private boolean targetAnimals = false;
    private boolean targetFriends = false;
    private boolean targetPlayers = true;
    private float attackRange = 3.0f;
    private float extraRange = 0.5f;
    private boolean onlyCrit = true;
    private boolean adaptiveHit = true;
    private boolean noItemInUse = true;
    private boolean noContainerOpen = true;
    private boolean noWallCheck = true;
    private boolean shieldBreak = true;
    private boolean smartSprint = false;
    private boolean antiGrim = true;
    private boolean autoJump = true;
    /** Delta-style aiming: snap the view straight onto the aim point instead of gliding to it. */
    private boolean instantAim = false;
    /** Delta-style silent rotations: the camera keeps the player's view, the body turns to the target. */
    private boolean silentAim = false;
    /** TEMP debug switch: forces silent aim off so the aim can be watched from first person. */
    private static final boolean SILENT_OFF = true;
    private String targetPriority = "Crosshair";
    private String moveCorrection = "Follow";

    // === Состояние ===
    private LivingEntity target;
    private final float[] ticks = {-1, -1, -1, -1, 0, -1, -1, -1, -1, -1, -1, -1};
    private final float[] pitchSamples = new float[30];
    private int hitAge = 0;
    private int aimTicks = 0;
    private int originalSlot = -1;
    public double reach;

    // === Плавные настройки наводки ===
    /** Aim speed in percent of the built-in maximum (lower = smoother, slower tracking). */
    private int aimSpeedPercent = 45;
    private final float yawSpeed = 26f;
    private final float pitchSpeed = 25f;
    /** Vertical aim speed/gain while airborne: jump-induced pitch movement is kept tiny on purpose. */
    private final float AIR_PITCH_MAX = 5f;
    /** Max body turn per tick in silent mode (the camera is free, so this is invisible). */
    private static final float SILENT_YAW_MAX = 35f;
    private static final float SILENT_PITCH_MAX = 22f;
    /** Max change of the smoothed pitch target per tick while airborne (jump swing limiter). */
    private static final float AIR_AIM_PITCH_STEP = 4f;
    private final float AIR_PITCH_GAIN = 0.15f;
    private final float smoothFactor = 0.09f;
    private final float predictTicks = 2.7f;
    private final boolean antiJitter = true;

    /** Low-passed aim angles: the target point can jump between hitbox points, the view should not. */
    private float smoothAimYaw;
    private float smoothAimPitch;
    private boolean hasSmoothAim;

    private float currentYawSpeed = 0f;
    private float currentPitchSpeed = 0f;
    private float currentSmoothFactor = 0.2f; // Стартуем сразу с 20% пути, а не с 1%
    private float currentPredictTicks = 0f;
    private boolean sprintBlocked;

    private Aura() {
        super("aura", Category.COMBAT);
        HudElementRegistry.addLast(OrbitDLC.id("aura_rotation"), (graphics, delta) -> {
            frame();
            AuraHandler.render(graphics, delta, isEnabled() ? target : null);
        });
    }

    @Override protected void onEnable() {
        if (ticks[9] == -1f) ticks[9] = (int) random(9f, 13f);
        ticks[8] = 2f;
        ticks[10] = 0f;
        ticks[11] = 0f;
        var p = Minecraft.getInstance().player;
        hasSmoothAim = false;
        Arrays.fill(pitchSamples, p != null ? p.getXRot() : 0f);
        yawVel = pitchVel = 0f;
        target = null;
        hitAge = 0;
    }

    @Override protected void onDisable() {
        ticks[10] = 0f;
        aimActive = false;
        yawVel = pitchVel = 0f;
        target = null;
        Look.setActive(false);
        hasSmoothAim = false;
        restoreSlot();
        com.orbitdlc.client.module.util.MoveUtil.setFollowing(false);
        currentYawSpeed = 0f;
        currentPitchSpeed = 0f;
        currentPredictTicks = 0f;
        currentSmoothFactor = 0.01f;
    }

    /**
     * Delta's silent-rotation lifecycle: while the aura has a target the free camera is kept and
     * the body is turned; when it stops the body glides back to the camera angles and only then is
     * the camera released, so nothing visibly snaps.
     *
     * @return true while the reset is still running (the caller should not aim this tick)
     */
    private boolean updateSilent(LocalPlayer p) {
        if (SILENT_OFF) {
            if (Look.isActive()) {
                Look.setActive(false);
            }
            return false;
        }
        if (silentAim && target != null) {
            Look.setActive(true);
            return false;
        }
        if (!Look.isActive()) {
            return false;
        }
        float dyaw = Mth.wrapDegrees(Look.yaw() - p.getYRot());
        float dpitch = Look.pitch() - p.getXRot();
        if (Math.abs(dyaw) < 1.0F && Math.abs(dpitch) < 1.0F) {
            p.setYRot(Look.yaw());
            p.setXRot(Look.pitch());
            Look.setActive(false);
            return false;
        }
        aim(Look.yaw(), Look.pitch(), 180F, 180F, 1.0F);
        return true;
    }

    private double getRealReach() {
        var p = Minecraft.getInstance().player;
        if (p == null) return 3.0;
        var attr = p.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
        return attr == null ? 3.0 : Math.min(attr.getValue(), 64.0);
    }

    private boolean pendingClick = false;

    public void tick(Minecraft mc) {
        // в начале tick():
        if (sprintBlocked) {
            mc.options.keySprint.setDown(InputConstants.isKeyDown(InputConstants.KEY_LCONTROL));
            sprintBlocked = false;
        }
        var p = mc.player;
        if (!isEnabled() || p == null || mc.level == null) {
            com.orbitdlc.client.module.util.MoveUtil.setFollowing(false);
            return;
        }

        // 1. Поиск цели
        if (target == null || !isValidTarget(target)) {
            LivingEntity prev = target;
            boolean fresh = prev == null || !isValidTarget(prev);
            target = (fresh && noWallCheck)
                    ? findTarget(false).or(() -> findTarget(true)).orElse(null)
                    : findTarget(true).orElse(null);
            if (target != prev && target != null) {
                yawVel = pitchVel = 0f;
                hasSmoothAim = false;
                ticks[10] = 0f;
                ticks[11] = 0f;
                Arrays.fill(pitchSamples, p.getXRot());
            }
        }

        restoreSlot();

        // Если цели нет — сбрасываем все плавные значения и выходим
        if (target == null) {
            // Still finish the silent-rotation reset: the body has to catch up with the camera.
            if (updateSilent(p)) { hitAge++; return; }
            aimActive = false;
            hasSmoothAim = false;
            yawVel = pitchVel = 0f;
            ticks[8] = 1f;
            com.orbitdlc.client.module.util.MoveUtil.setFollowing(false);
            currentYawSpeed = 0f;
            currentPitchSpeed = 0f;
            currentPredictTicks = 0f;
            currentSmoothFactor = 0.2f;
            hitAge++;
            return;
        }

        // Silent rotations: activate the free camera before the body starts turning, or finish the
        // reset if the mode was just switched off.
        if (updateSilent(p)) { hitAge++; return; }

        // 2. Наводка
        updateRotation(mc);


        // 3. Прыжок для крита: как в Delta - прыгаем, когда заряд удара готов и цель в радиусе.
        // Прыжок делается напрямую (jumpFromGround), а не эмуляцией пробела: эмуляция оставляла
        // клавишу в странном состоянии и не срабатывала при открытом чате/экране.
        if (onlyCrit && autoJump && p.onGround() && !p.isPassenger()
                && !p.isInWater() && !p.isInLava() && !p.onClimbable()) {
            double reach = Math.min(attackRange, 3.0) - 0.05;
            if (AuraUtil.withinReach(target, reach) && p.getAttackStrengthScale(0.5f) >= 0.9f) {
                p.jumpFromGround();
            }
        }

        // 3.1 "Умный спринт" (как в Delta): крит не проходит спринтом, поэтому спринт гасится
        // ещё в воздухе, до подлёта к цели, а не за тик до удара.
        if (onlyCrit && smartSprint && !p.onGround() && p.isSprinting()
                && p.getAttackStrengthScale(0.5f) >= 0.9f
                && AuraUtil.withinReach(target, Math.min(attackRange, 3.0))) {
            p.setSprinting(false);
        }

        // 4. Атака. This runs BEFORE this tick's rotation is applied: the body yaw in use here is
        // the one that was already sent with the previous tick's movement packet, so the server has
        // seen the rotation the attack was made with (Grim PacketOrderB "pre-attack").
        if (canAttackNow(mc)) {
            // Сброс спринта за 1 тик до удара (для крита и Grim)
            if (p.isSprinting()) {
                p.setSprinting(false);
                // no manual packet: the client already sends the sprint change itself, a second one is a duplicate
                return; // Ждем следующего тика, чтобы сервер обработал остановку спринта
            }

            // "Адаптивные удары" (как в Delta): на тик удара отпускаем клавиши движения,
            // чтобы не проскакивать мимо цели.
            if (adaptiveHit) {
                com.orbitdlc.client.module.util.MoveUtil.requestStop();
            }

            boolean hit = false;
            if (silentAim && Look.isActive() && mc.gameMode != null) {
                // "Simulated left click": go through the vanilla attack path (Minecraft#startAttack)
                // but point the crosshair pick at the aura target, because in silent mode the camera
                // looks somewhere else.
                var previousHit = mc.hitResult;
                var previousPick = mc.crosshairPickEntity;
                mc.hitResult = new net.minecraft.world.phys.EntityHitResult(target);
                mc.crosshairPickEntity = target;
                try {
                    hit = ((com.orbitdlc.client.mixin.MinecraftAccessor) mc).orbitdlc$startAttack();
                } finally {
                    mc.hitResult = previousHit;
                    mc.crosshairPickEntity = previousPick;
                }
            } else {
                hit = ((com.orbitdlc.client.mixin.MinecraftAccessor) mc).orbitdlc$startAttack();
            }

            if (hit) {
                hitAge = 0;
                ticks[5] = random(8f, 10f);
                ticks[9] = (int) random(9f, 13f);
                if (ticks[2] == -1f) ticks[4] = (int) random(30f, 35f);
                ticks[2] += 1f;
            }
        }

        // 5. The new rotation is applied AFTER the hit and will be sent with this tick's movement
        // packet, so the next attack always uses a rotation the server already knows.
        if (Look.isActive()) {
            applySilentStep(p);
        }

        hitAge++;
    }

    private boolean canAttackNow(Minecraft mc) {
        var p = mc.player;
        if (p == null || target == null) return false;

        if (p.getAttackStrengthScale(0.5f) < 1.0f) return false;

        double reach = Math.min(attackRange, 3.0) - 0.05;
        if (!AuraUtil.withinReach(target, reach)) return false;
        if (!AuraUtil.aimsAt(p.getEyePosition(), p.getYRot(), p.getXRot(), reach + 1.0, target, true)) return false;

        if (noContainerOpen && mc.gui.screen() != null
                && !(mc.gui.screen() instanceof ClickGui)
                && !(mc.gui.screen() instanceof ModuleSettings)) return false;

        if (onlyCrit) {
            // Ванильные условия крита: в падении, не в воде/на лестнице, не пассажир.
            // Спринт проверяется в tick(): за тик до удара он уже сброшен.
            if (p.onGround() || p.isPassenger()) return false;
            if (p.fallDistance <= 0.0f) return false;
            if (p.isInWater() || p.isInLava() || p.onClimbable()) return false;
            return true;
        }

        return true;
    }

    private void updateRotation(Minecraft mc) {
        var p = mc.player;
        if (p == null || target == null) return;

        Vec3 velocity = target.getDeltaMovement();
        boolean isMoving = (velocity.x * velocity.x + velocity.z * velocity.z > 0.0025);

        float targetTick = isMoving ? predictTicks : 0f;
        float step = 0.1f;
        if (currentPredictTicks < targetTick) {
            currentPredictTicks = Math.min(targetTick, currentPredictTicks + step);
        } else if (currentPredictTicks > targetTick) {
            currentPredictTicks = Math.max(targetTick, currentPredictTicks - step);
        }

        Vec3 predict = new Vec3(
                velocity.x * currentPredictTicks,
                target.onGround() ? velocity.y * currentPredictTicks : 0,
                velocity.z * currentPredictTicks);

        // Delta-style aiming: pick the nearest *visible* point of the hitbox (9x9x9 grid, centroid
        // of the visible ones) instead of the geometric centre, so the crosshair lands on a point
        // the server also sees through the same raycast.
        double aimReach = Math.min(attackRange, getRealReach());
        boolean throughWalls = aimMode.startsWith("FanTime") || noWallCheck;
        Vec3 aimVec = AuraUtil.getAimPoint(p.getEyePosition(), target, aimReach, throughWalls, predict);

        if (aimVec.lengthSqr() < 1.0E-8) {
            // Nothing visible (or no hit point in reach): keep the current look, like Delta's
            // Look.b()/Look.c() fallback.
            aimActive = false;
            return;
        }

        double horizontal = Math.hypot(aimVec.x, aimVec.z);
        float targetYaw = (float) Mth.wrapDegrees(Math.toDegrees(Math.atan2(aimVec.z, aimVec.x)) - 90.0);
        float targetPitch = (float) -Math.toDegrees(Math.atan2(aimVec.y, horizontal));

        // Standing right above / inside the target: the horizontal direction is pure noise, so the
        // yaw flips around and the aura "spins". Fade the yaw correction out as the target gets
        // closer to the vertical axis, and freeze it completely when the eye is inside the hitbox.
        if (target.getBoundingBox().inflate(0.05).contains(p.getEyePosition())) {
            targetYaw = p.getYRot();
        } else if (horizontal < 0.6) {
            float weight = (float) Mth.clamp(horizontal / 0.6, 0.0, 1.0);
            targetYaw = p.getYRot() + Mth.wrapDegrees(targetYaw - p.getYRot()) * weight;
        }
        targetPitch = Mth.clamp(targetPitch, -88.0F, 88.0F);

        // Delta's mace / elytra branch: outside FanTime the aim is not snapped, it lerps 80% of the
        // way and rides a slow three-sine wobble, applied with a huge turn speed.
        float time = p.tickCount + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        boolean maceAim = !aimMode.startsWith("FanTime")
                && (hasMaceInHotbar(p) || (p.isFallFlying() && AuraUtil.withinReach(target, 3.0)));
        if (maceAim) {
            float smoothW = (float) (Math.sin(time * 0.31) * 0.5
                    + Math.sin(time * 0.73 + 1.1) * 0.3
                    + Math.sin(time * 1.7 + 2.6) * 0.2);
            targetYaw = AuraUtil.lerpAngle(p.getYRot(), targetYaw, 0.8F, true) + smoothW;
            targetPitch = Mth.clamp(AuraUtil.lerpAngle(p.getXRot(), targetPitch, 0.8F, false) + smoothW, -90F, 90F);
        }

        // Delta's "bait" wobble from RotationProcessor: a hair of movement while a throwable is in
        // use, so the rotation never looks frozen at the exact same angle.
        float[] wobble = baitWobble(mc, p, time);
        targetYaw += wobble[0];
        targetPitch = Mth.clamp(targetPitch + wobble[1], -90F, 90F);

        // The chosen hitbox point can jump from one side of the body to the other (especially when
        // the player jumps over the target). Low-pass the angles: small flicker is damped hard, a
        // real direction change is followed quickly, so it becomes a sweep instead of a snap.
        if (!hasSmoothAim) {
            smoothAimYaw = targetYaw;
            smoothAimPitch = targetPitch;
            hasSmoothAim = true;
        } else {
            float deltaYaw = Mth.wrapDegrees(targetYaw - smoothAimYaw);
            float deltaPitch = targetPitch - smoothAimPitch;
            float total = Math.abs(deltaYaw) + Math.abs(deltaPitch);
            float rate = Mth.clamp(total / 15.0F, 0.3F, 0.9F);
            float appliedYaw = deltaYaw * rate;
            float appliedPitch = deltaPitch * rate;
            if (!p.onGround()) {
                // Jumping moves the eye and the aim point up/down a lot: do not chase it fully,
                // otherwise the crosshair visibly bobs with every jump.
                appliedPitch = Mth.clamp(appliedPitch, -AIR_AIM_PITCH_STEP, AIR_AIM_PITCH_STEP);
            }
            smoothAimYaw = Mth.wrapDegrees(smoothAimYaw + appliedYaw);
            smoothAimPitch += appliedPitch;
        }
        targetYaw = smoothAimYaw;
        targetPitch = smoothAimPitch;

        if (instantAim) {
            // Still routed through the per-frame applier (with mouse-grid snapping), otherwise a
            // 20 Hz snap looks like a slideshow. 720 deg/tick reaches the point within one frame.
            aim(targetYaw, targetPitch, 720F, 720F, 1.0F);
        } else if (maceAim) {
            aim(targetYaw, targetPitch, 180F, 180F, 0.9F);
        } else {
            float scale = Mth.clamp(aimSpeedPercent / 100f, 0.1f, 1f);
            float currentPitchSpeed = pitchSpeed * scale;
            if (!p.onGround()) currentPitchSpeed *= 1.3f;
            float gain = Math.max(0.12f, (aimMode.equals("Legit") ? 0.3f : 0.5f) * scale);
            if (aimMode.equals("Legit")) aim(targetYaw, targetPitch, yawSpeed * 0.9f * scale, currentPitchSpeed * 0.9f, gain);
            else aim(targetYaw, targetPitch, yawSpeed * scale, currentPitchSpeed, gain);
        }
        ticks[1] = (float) Mth.wrapDegrees(Math.toDegrees(Math.atan2(
                target.getZ() - p.getZ(), target.getX() - p.getX())) - 90.0);
    }

    private static boolean hasMaceInHotbar(Player player) {
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getItem(i).is(Items.MACE)) return true;
        }
        return false;
    }

    /**
     * Applies the silent rotation at tick time. The cap keeps the body turn smooth, the GCD snap
     * keeps it on the mouse grid, and because this runs before the player movement of the same tick
     * the server simulation sees a consistent (rotation, position) pair.
     */
    private void applySilentStep(LocalPlayer p) {
        if (!aimActive) {
            return;
        }
        float deltaYaw = Mth.wrapDegrees(aimYaw + aimYawRate - p.getYRot());
        float deltaPitch = aimPitch - p.getXRot();
        float stepYaw = Mth.clamp(deltaYaw, -SILENT_YAW_MAX, SILENT_YAW_MAX);
        float stepPitch = Mth.clamp(deltaPitch, -SILENT_PITCH_MAX, SILENT_PITCH_MAX);
        p.setYRot(AuraUtil.gcdStep(p.getYRot(), Mth.wrapDegrees(p.getYRot() + stepYaw), true));
        p.setXRot(Mth.clamp(AuraUtil.gcdStep(p.getXRot(),
                Mth.clamp(p.getXRot() + stepPitch, -90F, 90F), false), -90F, 90F));
    }

    /** Delta's throwable bait wobble; returns {yawOffset, pitchOffset} in degrees. */
    private static float[] baitWobble(Minecraft mc, Player player, float time) {
        if (!player.isUsingItem()) return new float[]{0F, 0F};
        var use = player.getUseItem();
        if (!(use.is(Items.WIND_CHARGE) || use.is(Items.ENDER_PEARL) || use.is(Items.SNOWBALL)
                || use.is(Items.SPLASH_POTION) || use.is(Items.DRIED_KELP))) {
            return new float[]{0F, 0F};
        }
        float sw = (float) ((Math.sin(time * 0.8) * 11.0
                + Math.sin(time * 0.04 + 17.2) * 1.5
                + Math.sin(time * 0.11 + 5.8) * 3.0
                + Math.sin(time * 0.07 + 12.3)) / 6.0);
        float sh = (float) ((Math.sin(time * 0.1) + Math.sin(time * 0.03 + 54.1) * 0.5) / 4.0);
        return new float[]{Mth.clamp(sw, -0.15F, 0.15F), Mth.clamp(sh, -0.15F, 0.15F)};
    }

    private float yawVel;
    private float pitchVel;
    private float aimYaw, aimPitch, aimYawMax, aimPitchMax, aimGain;
    private boolean aimActive;
    private long lastFrame;
    private long aimTime;
    private float aimYawRate, aimPitchRate; // how fast the aim point moves, degrees per tick

    /** Once per tick: only remembers where to look. The turning itself happens every frame in frame(). */
    private void aim(float yaw, float pitch, float yawMax, float pitchMax, float gain) {
        // remember how fast the aim point itself moves, so a running target is followed without lag
        aimYawRate = aimActive ? Mth.wrapDegrees(yaw - aimYaw) : 0f;
        aimPitchRate = aimActive ? pitch - aimPitch : 0f;
        aimTime = System.nanoTime();
        aimYaw = yaw;
        aimPitch = pitch;
        aimYawMax = yawMax;
        aimPitchMax = pitchMax;
        aimGain = gain;
        aimActive = true;
    }

    /** Runs every rendered frame (HUD callback), so the camera turns in tiny steps instead of 20 jumps per second. */
    private void frame() {
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0f : Mth.clamp((now - lastFrame) / 50_000_000f, 0f, 2f); // in ticks
        lastFrame = now;
        var p = Minecraft.getInstance().player;
        if (!isEnabled() || !aimActive || p == null || dt <= 0f) return;
        // Silent rotations are tick-based (see tick()): the camera does not follow the body, so the
        // per-frame interpolation is pointless and would only change the yaw after the move packet.
        if (Look.isActive()) return;
        // the aim point was computed at the last tick: move it on by the time passed since then
        float ahead = Mth.clamp((now - aimTime) / 50_000_000f, 0f, 1.5f);
        float diffYaw = Mth.wrapDegrees(aimYaw + aimYawRate * ahead - p.getYRot());
        float diffPitch = aimPitch + aimPitchRate * ahead - p.getXRot();
        if (instantAim) {
            // Instant mode must not wait for the acceleration ramp, otherwise the view lags a few
            // frames behind every snap (the "jerky" feel). Speed is set directly, the step is still
            // limited by noOvershoot below, so the frame it lands on is exact.
            yawVel = Mth.clamp(diffYaw, -aimYawMax, aimYawMax);
            pitchVel = Mth.clamp(diffPitch, -aimPitchMax, aimPitchMax);
        } else {
            yawVel = smoothVel(yawVel, diffYaw, aimYawMax, aimGain, dt, aimYawRate);
            // while jumping / in the air the vertical aim is frozen: the height keeps changing and made a wave
            // In the air the crosshair only moves if it has left the target's hitbox: no wave, but it still hits.
            boolean airborne = !p.onGround();
            boolean onTarget = airborne && target != null
                    && AuraUtil.aimsAt(p.getEyePosition(), p.getYRot(), p.getXRot(), 5.0, target, true);
            if (onTarget) {
                // The crosshair is still inside the hitbox: any further vertical correction during a
                // jump is just the eye height moving the aim point around, so do not move at all.
                pitchVel = 0f;
            } else {
                // In the air the vertical aim is heavily damped: a jump moves the eye (and therefore
                // the aim point) by a lot every tick, and a fast up/down sweep of the crosshair is a
                // textbook rotation-check flag. Small speed, small gain, no aim-point lag term.
                float maxPitch = airborne ? Math.min(aimPitchMax, AIR_PITCH_MAX) : aimPitchMax;
                float gain = airborne ? aimGain * AIR_PITCH_GAIN : aimGain;
                pitchVel = smoothVel(pitchVel, diffPitch, maxPitch, gain, dt, airborne ? 0f : aimPitchRate);
            }
        }
        // Mouse-grid snap (Delta's RotationProcessor.a): every applied step is a whole number of
        // the sensitivity grid, so a rotation check sees ordinary mouse input.
        float newYaw = p.getYRot() + noOvershoot(yawVel * dt, diffYaw);
        p.setYRot(AuraUtil.gcdStep(p.getYRot(), newYaw, true));
        float newPitch = Mth.clamp(p.getXRot() + noOvershoot(pitchVel * dt, diffPitch), -90f, 90f);
        p.setXRot(AuraUtil.gcdStep(p.getXRot(), newPitch, false));
    }

    /** Speed (degrees per tick) eases towards the wanted speed; same top speed as before, scaled by frame time. */
    private static float smoothVel(float vel, float diff, float max, float gain, float dt, float rate) {
        // rate is added so the camera keeps pace with a moving aim point instead of trailing behind it
        float want = Mth.clamp(diff * gain + rate, -max, max);
        float ease = 1f - (float) Math.pow(0.5, dt);
        return vel + Mth.clamp((want - vel) * ease, -10f * dt, 10f * dt);
    }

    private static float noOvershoot(float step, float diff) {
        return step * diff > 0 && Math.abs(step) > Math.abs(diff) ? diff : step;
    }

    private void restoreSlot() {
        var p = Minecraft.getInstance().player;
        if (p == null) return;
        if (shieldBreak && target != null && target.isBlocking()) return;
        if (originalSlot != -1) {
            p.getInventory().setSelectedSlot(originalSlot);
            originalSlot = -1;
        }
    }

    private int findAxeInHotbar() {
        var p = Minecraft.getInstance().player;
        if (p == null) return -1;
        for (int i = 0; i < 9; i++) if (p.getInventory().getItem(i).is(ItemTags.AXES)) return i;
        return -1;
    }

    private Optional<LivingEntity> findTarget(boolean throughWalls) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return Optional.empty();
        var p = mc.player;
        Vec3 eye = p.getEyePosition();
        double reach = Math.min(attackRange, getRealReach()) + extraRange;
        Comparator<LivingEntity> order = switch (targetPriority) {
            case "Distance" -> Comparator.comparingDouble(AuraUtil::distanceSq);
            case "HP" -> Comparator.comparingDouble(LivingEntity::getHealth);
            default -> Comparator.comparingDouble(e -> {
                Vec3 dir = Vec3.directionFromRotation(p.getXRot(), p.getYRot());
                return Math.acos(Mth.clamp(dir.dot(
                        e.getBoundingBox().getCenter().subtract(eye).normalize()), -1, 1));
            });
        };
        Stream<LivingEntity> s = StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .filter(e -> e != p && e.isAlive())
                .filter(e -> AuraUtil.distanceSq(eye, e) <= reach * reach)
                .filter(this::isValidTarget);
        if (!throughWalls) s = s.filter(e -> hasLoS(eye, e, reach));
        return s.min(order);
    }

    private static boolean hasLoS(Vec3 eye, LivingEntity e, double reach) {
        Vec3 c = e.getBoundingBox().getCenter();
        double dx = c.x - eye.x, dy = c.y - eye.y, dz = c.z - eye.z;
        float yaw = (float) Mth.wrapDegrees(Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        return AuraUtil.aimsAt(eye, yaw, pitch, reach, e, false);
    }

    private boolean isValidTarget(LivingEntity e) {
        if (e == null || !e.isAlive()) return false;
        if (e instanceof Player p) {
            String name = p.getScoreboardName();
            boolean friend = isFriendSafe(name);
            boolean naked = p.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
                    && p.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
                    && p.getItemBySlot(EquipmentSlot.LEGS).isEmpty()
                    && p.getItemBySlot(EquipmentSlot.FEET).isEmpty();
            if (!targetPlayers) return false;
            if (friend) return targetFriends;
            return !naked || targetNoArmor;
        }
        if (e instanceof Monster || e instanceof Ghast || e instanceof EnderDragon
                || isKind(e, "Slime", "MagmaCube", "IronGolem", "SnowGolem"))
            return targetHostiles;
        if (e instanceof Animal || e instanceof AmbientCreature || e instanceof Allay)
            return targetAnimals;
        return false;
    }

    private static boolean isKind(LivingEntity e, String... names) {
        String sn = e.getClass().getSimpleName();
        for (String n : names) if (sn.equals(n)) return true;
        return false;
    }

    private static boolean isFriendSafe(String name) {
        for (String method : new String[]{"isFriend", "contains", "has", "isFriendByName"}) {
            try {
                var m = OrbitFriends.class.getMethod(method, String.class);
                return (boolean) m.invoke(null, name);
            } catch (Exception ignored) {}
        }
        return false;
    }

    @Override public JsonObject saveSettings() {
        var s = super.saveSettings();
        s.addProperty("aimMode", aimMode);
        s.addProperty("targetNoArmor", targetNoArmor);
        s.addProperty("targetHostiles", targetHostiles);
        s.addProperty("targetAnimals", targetAnimals);
        s.addProperty("targetFriends", targetFriends);
        s.addProperty("targetPlayers", targetPlayers);
        s.addProperty("attackRange", attackRange);
        s.addProperty("extraRange", extraRange);
        s.addProperty("onlyCrit", onlyCrit);
        s.addProperty("adaptiveHit", adaptiveHit);
        s.addProperty("noItemInUse", noItemInUse);
        s.addProperty("noContainerOpen", noContainerOpen);
        s.addProperty("noWallCheck", noWallCheck);
        s.addProperty("shieldBreak", shieldBreak);
        s.addProperty("smartSprint", smartSprint);
        s.addProperty("targetPriority", targetPriority);
        s.addProperty("moveCorrection", moveCorrection);
        s.addProperty("antiGrim", antiGrim);
        s.addProperty("autoJump", autoJump);
        s.addProperty("instantAim", instantAim);
        s.addProperty("silentAim", silentAim);
        s.addProperty("aimSpeedPercent", aimSpeedPercent);
        return s;
    }

    @Override public void loadSettings(JsonObject s) {
        aimMode = s.has("aimMode") ? s.get("aimMode").getAsString() : "FanTime";
        targetNoArmor = !s.has("targetNoArmor") || s.get("targetNoArmor").getAsBoolean();
        targetHostiles = s.has("targetHostiles") && s.get("targetHostiles").getAsBoolean();
        targetAnimals = s.has("targetAnimals") && s.get("targetAnimals").getAsBoolean();
        targetFriends = s.has("targetFriends") && s.get("targetFriends").getAsBoolean();
        targetPlayers = !s.has("targetPlayers") || s.get("targetPlayers").getAsBoolean();
        attackRange = s.has("attackRange") ? s.get("attackRange").getAsFloat() : 3f;
        extraRange = s.has("extraRange") ? s.get("extraRange").getAsFloat() : 0.5f;
        onlyCrit = !s.has("onlyCrit") || s.get("onlyCrit").getAsBoolean();
        adaptiveHit = !s.has("adaptiveHit") || s.get("adaptiveHit").getAsBoolean();
        noItemInUse = !s.has("noItemInUse") || s.get("noItemInUse").getAsBoolean();
        noContainerOpen = !s.has("noContainerOpen") || s.get("noContainerOpen").getAsBoolean();
        noWallCheck = !s.has("noWallCheck") || s.get("noWallCheck").getAsBoolean();
        shieldBreak = !s.has("shieldBreak") || s.get("shieldBreak").getAsBoolean();
        smartSprint = s.has("smartSprint") && s.get("smartSprint").getAsBoolean();
        targetPriority = s.has("targetPriority") ? s.get("targetPriority").getAsString() : "Crosshair";
        moveCorrection = s.has("moveCorrection") ? s.get("moveCorrection").getAsString() : "Follow";
        antiGrim = !s.has("antiGrim") || s.get("antiGrim").getAsBoolean();
        autoJump = !s.has("autoJump") || s.get("autoJump").getAsBoolean();
        instantAim = s.has("instantAim") && s.get("instantAim").getAsBoolean();
        silentAim = s.has("silentAim") && s.get("silentAim").getAsBoolean();
        aimSpeedPercent = s.has("aimSpeedPercent") ? Math.clamp(s.get("aimSpeedPercent").getAsInt(), 10, 100) : 45;
    }

    @Override public String description() { return "Automatically aims and attacks nearby targets."; }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("Aura", parent) {
            @Override protected void init() {
                int row = 0;

                row = choicesAt(java.util.List.of("FanTime", "FanTime FOV", "Legit"),
                        i -> switch (i) {
                            case 0 -> aimMode.equals("FanTime");
                            case 1 -> aimMode.equals("FanTimeFOV");
                            default -> aimMode.equals("Legit");
                        },
                        i -> aimMode = switch (i) {
                            case 0 -> "FanTime";
                            case 1 -> "FanTimeFOV";
                            default -> "Legit";
                        }, row);
                row += 4;
                toggleAt("Instant aim", row, () -> instantAim, () -> instantAim = !instantAim); row += 22;
                toggleAt("Silent aim", row, () -> silentAim, () -> silentAim = !silentAim); row += 22;
                slider("Aim speed", "%", row, 10, 100, () -> aimSpeedPercent, value -> aimSpeedPercent = value); row += 24;

                row = choicesAt(java.util.List.of("Focus", "Free", "Follow"),
                        i -> switch (i) {
                            case 0 -> moveCorrection.equals("Focus");
                            case 1 -> moveCorrection.equals("Free");
                            default -> moveCorrection.equals("Follow");
                        },
                        i -> moveCorrection = switch (i) {
                            case 0 -> "Focus";
                            case 1 -> "Free";
                            default -> "Follow";
                        }, row);
                row += 4;

                row = choicesAt(java.util.List.of("Crosshair", "Distance", "HP"),
                        i -> switch (i) {
                            case 0 -> targetPriority.equals("Crosshair");
                            case 1 -> targetPriority.equals("Distance");
                            default -> targetPriority.equals("HP");
                        },
                        i -> targetPriority = switch (i) {
                            case 0 -> "Crosshair";
                            case 1 -> "Distance";
                            default -> "HP";
                        }, row);
                row += 4;

                toggleAt("No armor", row, () -> targetNoArmor, () -> targetNoArmor = !targetNoArmor); row += 22;
                toggleAt("Hostiles", row, () -> targetHostiles, () -> targetHostiles = !targetHostiles); row += 22;
                toggleAt("Animals", row, () -> targetAnimals, () -> targetAnimals = !targetAnimals); row += 22;
                toggleAt("Friends", row, () -> targetFriends, () -> targetFriends = !targetFriends); row += 22;
                toggleAt("Players", row, () -> targetPlayers, () -> targetPlayers = !targetPlayers); row += 22;

                slider("Attack range", " m", row, 1, 60,
                        () -> Math.round(attackRange * 10), v -> attackRange = v / 10f); row += 24;
                slider("Extra range", " m", row, 1, 30,
                        () -> Math.round(extraRange * 10), v -> extraRange = v / 10f); row += 24;

                toggleAt("Only crits", row, () -> onlyCrit, () -> onlyCrit = !onlyCrit); row += 22;
                toggleAt("Auto Jump", row, () -> autoJump, () -> autoJump = !autoJump); row += 22;
                toggleAt("Adaptive hit", row, () -> adaptiveHit, () -> adaptiveHit = !adaptiveHit); row += 22;
                toggleAt("No item in use", row, () -> noItemInUse, () -> noItemInUse = !noItemInUse); row += 22;
                toggleAt("No container", row, () -> noContainerOpen, () -> noContainerOpen = !noContainerOpen); row += 22;
                toggleAt("No wall check", row, () -> noWallCheck, () -> noWallCheck = !noWallCheck); row += 22;
                toggleAt("Shield break", row, () -> shieldBreak, () -> shieldBreak = !shieldBreak); row += 22;
                toggleAt("Smart sprint", row, () -> smartSprint, () -> smartSprint = !smartSprint); row += 22;
                toggleAt("Anti-Grim", row, () -> antiGrim, () -> antiGrim = !antiGrim); row += 22;
            }
        };
    }

    private static float random(float min, float max) {
        return (float) (Math.random() * (max - min) + min);
    }
}
