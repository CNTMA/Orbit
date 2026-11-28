package com.orbitdlc.client.module.combat;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.orbitdlc.OrbitDLC;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.module.util.AuraUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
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
import com.orbitdlc.client.ui.ModuleSettings;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.social.OrbitFriends;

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
    private final float yawSpeed = 26f;
    private final float pitchSpeed = 25f;
    private final float smoothFactor = 0.09f;
    private final float predictTicks = 2.7f;
    private final boolean antiJitter = true;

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
        restoreSlot();
        com.orbitdlc.client.module.util.MoveUtil.setFollowing(false);
        currentYawSpeed = 0f;
        currentPitchSpeed = 0f;
        currentPredictTicks = 0f;
        currentSmoothFactor = 0.01f;
    }

    private double getRealReach() {
        var p = Minecraft.getInstance().player;
        if (p == null) return 3.0;
        var attr = p.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
        return attr == null ? 3.0 : Math.min(attr.getValue(), 64.0);
    }

    private boolean pendingClick = false;

    private boolean jumpPressed;

    public void tick(Minecraft mc) {
        if (jumpPressed) {
            // give the key back to the player: still down if he is holding space himself
            mc.options.keyJump.setDown(InputConstants.isKeyDown(InputConstants.KEY_SPACE));
            jumpPressed = false;
        }

        // в начале tick(), после блока jumpPressed:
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
                ticks[10] = 0f;
                ticks[11] = 0f;
                Arrays.fill(pitchSamples, p.getXRot());
            }
        }

        restoreSlot();

        // Если цели нет — сбрасываем все плавные значения и выходим
        if (target == null) {
            aimActive = false;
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

        // 2. Наводка
        updateRotation(mc);

        // 3. Прыжок для крита (если цель в радиусе и меч готов)
        if (onlyCrit && autoJump && !mc.options.keyJump.isDown() && p.onGround() && !p.isInWater() && !p.onClimbable()) {
            double reach = Math.min(attackRange, 3.0) - 0.05;
            if (AuraUtil.withinReach(target, reach) && p.getAttackStrengthScale(0.5f) >= 0.9f) {
                mc.options.keyJump.setDown(true); // real input, so the server sees a jump key press
                jumpPressed = true;
            }
        }

        // 4. Атака
        if (canAttackNow(mc)) {
            // Сброс спринта за 1 тик до удара (для крита и Grim)
            if (p.isSprinting()) {
                p.setSprinting(false);
                // no manual packet: the client already sends the sprint change itself, a second one is a duplicate
                return; // Ждем следующего тика, чтобы сервер обработал остановку спринта
            }

            // Бьем
            ((com.orbitdlc.client.mixin.MinecraftAccessor) mc).orbitdlc$startAttack();
            hitAge = 0;
            ticks[5] = random(8f, 10f);
            ticks[9] = (int) random(9f, 13f);
            if (ticks[2] == -1f) ticks[4] = (int) random(30f, 35f);
            ticks[2] += 1f;

            // в блоке «4. Атака»:
            if (p.isSprinting()) {
                p.setSprinting(false);
                mc.options.keySprint.setDown(false); // не даёт клиенту снова включить спринт до удара
                sprintBlocked = true;
                return;
            }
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
            if (p.onGround()) return false;
            if (p.fallDistance > 0.0f && !p.isInWater() && !p.onClimbable()) return true;
            if (p.getDeltaMovement().y > 0) return false;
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

        double predictX = velocity.x * currentPredictTicks;
        double predictZ = velocity.z * currentPredictTicks;
        double predictY = target.onGround() ? velocity.y * currentPredictTicks : 0;

        Vec3 playerVelocity = p.getDeltaMovement();
        Vec3 playerEye = p.getEyePosition().add(playerVelocity.scale(currentPredictTicks * 0.5));

        Vec3 aimPos = target.getBoundingBox().getCenter().add(predictX, predictY, predictZ);
        Vec3 offset = aimPos.subtract(playerEye);

        float targetYaw = (float) Mth.wrapDegrees(Math.toDegrees(Math.atan2(offset.z, offset.x)) - 90.0);
        float targetPitch = (float) -Math.toDegrees(Math.atan2(offset.y, Math.hypot(offset.x, offset.z)));

        float currentPitchSpeed = pitchSpeed;
        if (!p.onGround()) currentPitchSpeed *= 1.3f;

        if (aimMode.equals("Legit")) aim(targetYaw, targetPitch, yawSpeed * 0.9f, currentPitchSpeed * 0.9f, 0.3f);
        else aim(targetYaw, targetPitch, yawSpeed, currentPitchSpeed, 0.5f);
        ticks[1] = (float) Mth.wrapDegrees(Math.toDegrees(Math.atan2(
                target.getZ() - p.getZ(), target.getX() - p.getX())) - 90.0);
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
        // the aim point was computed at the last tick: move it on by the time passed since then
        float ahead = Mth.clamp((now - aimTime) / 50_000_000f, 0f, 1.5f);
        float diffYaw = Mth.wrapDegrees(aimYaw + aimYawRate * ahead - p.getYRot());
        float diffPitch = aimPitch + aimPitchRate * ahead - p.getXRot();
        yawVel = smoothVel(yawVel, diffYaw, aimYawMax, aimGain, dt, aimYawRate);
        // while jumping / in the air the vertical aim is frozen: the height keeps changing and made a wave
        // In the air the crosshair only moves if it has left the target's hitbox: no wave, but it still hits.
        boolean airborne = !p.onGround();
        boolean onTarget = airborne && target != null
                && AuraUtil.aimsAt(p.getEyePosition(), p.getYRot(), p.getXRot(), 4.0, target, true);
        if (onTarget) pitchVel = 0f;
        else pitchVel = smoothVel(pitchVel, diffPitch, aimPitchMax, airborne ? aimGain * 0.6f : aimGain, dt,
                airborne ? 0f : aimPitchRate);
        p.setYRot(p.getYRot() + noOvershoot(yawVel * dt, diffYaw));
        p.setXRot(Mth.clamp(p.getXRot() + noOvershoot(pitchVel * dt, diffPitch), -90f, 90f));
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