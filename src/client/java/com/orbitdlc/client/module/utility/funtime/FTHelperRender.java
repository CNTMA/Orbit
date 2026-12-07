package com.orbitdlc.client.module.utility.funtime;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.orbitdlc.client.module.utility.funtime.FTHelper.Option;
import com.orbitdlc.client.module.utility.reallyworld.RWHelperRender;
import com.orbitdlc.client.social.OrbitFriends;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class FTHelperRender {
    private static final int TARGET_COLOR = 0xFF00FF00;
    private static final int CIRCLE_SEGMENTS = 64;
    private static final List<EquipmentSlot> ARMOR = List.of(
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private static final float[] CIRCLE_X = new float[CIRCLE_SEGMENTS + 1];
    private static final float[] CIRCLE_Z = new float[CIRCLE_SEGMENTS + 1];

    static {
        for (int index = 0; index <= CIRCLE_SEGMENTS; index++) {
            double angle = Math.TAU * index / CIRCLE_SEGMENTS;
            CIRCLE_X[index] = (float) Math.cos(angle);
            CIRCLE_Z[index] = (float) Math.sin(angle);
        }
    }

    private FTHelperRender() {}

    static void submit(LevelRenderContext context) {
        var helper = FTHelper.INSTANCE;
        var client = Minecraft.getInstance();
        var player = client.player;
        if (!helper.isEnabled() || client.level == null || player == null) return;
        var pose = context.poseStack();
        var collector = context.submitNodeCollector();
        var camera = context.levelState().cameraRenderState.pos;
        var pos = player.blockPosition();
        int color = helper.previewColor();
        boolean dragon = helper.shows(Option.DRAGON_ZONE);
        if (helper.shows(Option.TRAP) && holds(player, Items.NETHERITE_SCRAP)) {
            int radius = dragon ? 3 : 2;
            var box = box(pos, -radius, 0, -radius, radius + 1, dragon ? 6 : 4, radius + 1);
            drawBoxes(pose, collector, camera, client.level, player, List.of(box), color);
        }
        if (helper.shows(Option.PLAST) && holds(player, Items.DRIED_KELP)) {
            drawBoxes(pose, collector, camera, client.level, player, plastBoxes(pos, player.getYRot(), player.getXRot(), dragon), color);
        }
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        if ((helper.shows(Option.DISORIENTATION) && holds(player, Items.ENDER_EYE))
                || (helper.shows(Option.DUST) && holds(player, Items.SUGAR))) {
            Vec3 center = player.getPosition(partial);
            int circleColor = playerNear(client.level, player, center, 10) ? TARGET_COLOR : color;
            drawCircle(pose, collector, center.subtract(camera).add(0, 0.025, 0), 10, circleColor);
        }
        if (helper.shows(Option.SNOWBALL) && holds(player, Items.SNOWBALL)) {
            drawSnowball(pose, collector, camera, client.level, player, partial, color, helper.lineWidth());
        }
        if (helper.shows(Option.DRILL) && client.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK) {
            Drill drill = drill(player.getMainHandItem());
            if (drill != null) {
                var area = drillBox(hit.getBlockPos(), hit.getDirection(), drill);
                RWHelperRender.submitBox(pose, collector, relative(area, camera), color);
            }
        }
    }

    private static boolean holds(LocalPlayer player, Item item) {
        return player.getMainHandItem().is(item) || player.getOffhandItem().is(item);
    }

    static List<AABB> plastBoxes(BlockPos pos, float yaw, float pitch, boolean dragon) {
        int radius = dragon ? 3 : 2;
        int height = dragon ? 7 : 5;
        if (Math.abs(pitch) > 45) {
            int bottom = pitch < 0 ? 3 : -3;
            return List.of(box(pos, -radius, bottom, -radius,
                    radius + 1, pitch < 0 ? height : -1, radius + 1));
        }
        int sector = Math.floorMod(Math.round(yaw / 45), 8);
        if ((sector & 1) == 0) {
            var direction = Direction.fromYRot(sector * 45);
            var origin = pos.relative(direction, 3).below();
            boolean x = direction.getAxis() == Direction.Axis.X;
            return List.of(box(origin, x ? -1 : -radius, 0, x ? -radius : -1,
                    x ? 1 : radius + 1, height, x ? radius + 1 : 1));
        }
        // Diagonal walls are two staggered rows of columns.
        int startX = sector <= 3 ? -3 : 2;
        int startZ = sector == 3 || sector == 5 ? -2 : 2;
        int slope = sector == 3 || sector == 7 ? -1 : 1;
        var origin = pos.offset(startX, -1, startZ);
        var boxes = new ArrayList<AABB>();
        for (int step = -radius; step <= radius; step++) {
            boxes.add(box(origin, step, 0, slope * step, step + 2, height, slope * step + 1));
        }
        return boxes;
    }

    private static AABB box(BlockPos origin, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        return new AABB(origin.getX() + minX, origin.getY() + minY, origin.getZ() + minZ,
                origin.getX() + maxX, origin.getY() + maxY, origin.getZ() + maxZ);
    }

    private static void drawBoxes(PoseStack pose, SubmitNodeCollector collector, Vec3 camera, ClientLevel level,
                                  LocalPlayer player, List<AABB> boxes, int fallback) {
        boolean occupied = level.players().stream().anyMatch(other -> isTarget(player, other)
                && boxes.stream().anyMatch(box -> box.contains(other.position())));
        int color = occupied ? TARGET_COLOR : fallback;
        for (var box : boxes) RWHelperRender.submitBox(pose, collector, relative(box, camera), color);
    }

    private static AABB relative(AABB box, Vec3 camera) {
        return box.deflate(0.01).move(-camera.x, -camera.y, -camera.z);
    }

    private static boolean isTarget(LocalPlayer player, Player other) {
        return other != player && other.isAlive() && !other.isSpectator()
                && (!other.isInvisible() || ARMOR.stream().anyMatch(slot -> !other.getItemBySlot(slot).isEmpty()))
                && !OrbitFriends.contains(other.getGameProfile().name());
    }

    private static boolean playerNear(ClientLevel level, LocalPlayer player, Vec3 center, double radius) {
        return level.players().stream().anyMatch(other -> isTarget(player, other)
                && other.position().distanceToSqr(center) <= radius * radius);
    }

    private static void drawSnowball(PoseStack pose, SubmitNodeCollector collector, Vec3 camera, ClientLevel level,
                                     LocalPlayer player, float partial, int fallback, float width) {
        Vec3 point = player.getEyePosition(partial);
        Vec3 velocity = Vec3.directionFromRotation(player.getXRot(), player.getYRot()).scale(1.5)
                .add(0, player.getDeltaMovement().y * 0.5, 0);
        var path = new ArrayList<Vec3>();
        path.add(point.subtract(camera));
        for (int step = 0; step < 200; step++) {
            Vec3 next = point.add(velocity);
            var hit = level.clip(new ClipContext(point, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            boolean landed = hit.getType() != HitResult.Type.MISS;
            if (landed) next = hit.getLocation();
            path.add(next.subtract(camera));
            if (landed || next.y < level.getMinY()) {
                int color = playerNear(level, player, next, 5) ? TARGET_COLOR : fallback;
                drawTrajectory(pose, collector, path, color, width);
                drawCircle(pose, collector, next.subtract(camera).add(0, 0.025, 0), 5, color);
                return;
            }
            point = next;
            velocity = velocity.scale(0.99).add(0, -0.03, 0);
        }
    }

    private static void drawTrajectory(PoseStack pose, SubmitNodeCollector collector, List<Vec3> path, int color, float width) {
        int segments = path.size() - 1;
        int rgb = color & 0x00FFFFFF;
        collector.submitCustomGeometry(pose, RenderTypes.linesTranslucentNoDepthWrite(), (matrix, vertices) -> {
            for (int index = 0; index < segments; index++) {
                int start = rgb | (255 * index / segments << 24);
                int end = rgb | (255 * (index + 1) / segments << 24);
                line(matrix, vertices, path.get(index), path.get(index + 1), start, end, width);
            }
        });
    }

    private static void drawCircle(PoseStack pose, SubmitNodeCollector collector, Vec3 center, double radius, int color) {
        collector.submitCustomGeometry(pose, RenderTypes.lines(), (matrix, vertices) -> {
            for (int index = 0; index < CIRCLE_SEGMENTS; index++) {
                int next = index + 1;
                var start = center.add(CIRCLE_X[index] * radius, 0, CIRCLE_Z[index] * radius);
                var end = center.add(CIRCLE_X[next] * radius, 0, CIRCLE_Z[next] * radius);
                line(matrix, vertices, start, end, color, color, 2);
            }
        });
    }

    private static void line(PoseStack.Pose pose, VertexConsumer vertices, Vec3 start, Vec3 end,
                             int startColor, int endColor, float width) {
        var direction = end.subtract(start).normalize();
        if (direction.lengthSqr() == 0) return;
        float x = (float) direction.x, y = (float) direction.y, z = (float) direction.z;
        vertices.addVertex(pose, (float) start.x, (float) start.y, (float) start.z)
                .setColor(startColor).setLineWidth(width).setNormal(pose, x, y, z);
        vertices.addVertex(pose, (float) end.x, (float) end.y, (float) end.z)
                .setColor(endColor).setLineWidth(width).setNormal(pose, x, y, z);
    }

    record Drill(int radius, int depth) {}

    private static Drill drill(ItemStack stack) {
        if (!stack.is(ItemTags.PICKAXES)) return null;
        var custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom != null) {
            var enchants = custom.copyTag().getCompoundOrEmpty("PublicBukkitValues")
                    .getListOrEmpty("minecraft:custom-enchantments");
            for (int i = 0; i < enchants.size(); i++) {
                var enchant = enchants.getCompoundOrEmpty(i);
                String name = enchant.getStringOr("minecraft:type", "").toLowerCase(Locale.ROOT);
                if (name.contains("mega")) return new Drill(4, 5);
                if (name.contains("bulldozer")) {
                    return new Drill(1, enchant.getIntOr("minecraft:level", 0) >= 2 ? 3 : 1);
                }
            }
        }
        var lore = stack.get(DataComponents.LORE);
        if (lore == null) return null;
        for (var line : lore.lines()) {
            String text = line.getString().toLowerCase(Locale.ROOT);
            if (text.contains("9x9x5") || text.contains("мега-бульдозер")) return new Drill(4, 5);
            if (text.contains("бульдозер ii")) return new Drill(1, 3);
            if (text.contains("бульдозер i")) return new Drill(1, 1);
        }
        return null;
    }

    static AABB drillBox(BlockPos pos, Direction face, Drill drill) {
        var axis = face.getAxis();
        int x = axis == Direction.Axis.X ? 0 : drill.radius;
        int y = axis == Direction.Axis.Y ? 0 : drill.radius;
        int z = axis == Direction.Axis.Z ? 0 : drill.radius;
        var far = pos.relative(face.getOpposite(), drill.depth - 1);
        return new AABB(Math.min(pos.getX(), far.getX()) - x, Math.min(pos.getY(), far.getY()) - y,
                Math.min(pos.getZ(), far.getZ()) - z, Math.max(pos.getX(), far.getX()) + x + 1,
                Math.max(pos.getY(), far.getY()) + y + 1, Math.max(pos.getZ(), far.getZ()) + z + 1);
    }
}
