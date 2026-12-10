package dev.orbitvisual.module;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.lang.ref.WeakReference;
import java.util.regex.Pattern;

public final class FTHelperModule extends SliderModule {
    public enum Tool {
        TRAP(Items.NETHERITE_SCRAP, "трапка|trap", -1),
        AURA(null, "бож(?:ья|ия)\\s+аура", 0xffd98a),
        SNOWBALL(Items.SNOWBALL, "снежок\\s+заморозк[аи]", 0x8fe6ff),
        PLATE(null, "пласт", 0x9caaff),
        DUST(null, "явная\\s+пыль", 0xffd16e),
        FIREBALL(null, "огненный\\s+шар", 0xff9670),
        DISORIENTATION(null, "дезор(?:и)?ентация", 0xce9bff);

        private final Pattern pattern;
        private final Item material;
        private final int rgb;

        Tool(Item material, String names, int rgb) {
            this.material = material;
            this.pattern = Pattern.compile("(?iuU)\\b(?:" + names + ")\\b");
            this.rgb = rgb;
        }

        public int color() { return rgb < 0 ? ThemeModule.active().accent : rgb; }
    }

    public record Held(Tool tool, boolean cooling) {}
    record Preview(double x, double y, double z, float halfWidth, float opacity, float glow, float speed,
                   int color, boolean ring, Direction.Axis normal) {}
    private static final Tool[] TOOLS = Tool.values();
    private WeakReference<ClientLevel> lastLevel = new WeakReference<>(null);
    private int lastThrowTick;
    private Vec3 snowImpact;

    public FTHelperModule(Path config) {
        super(config, "ftHelper", "FTHelper",
                new Slider("radius", "Область трапки", "Блоков от центра", 1, 4, 2, " бл."),
                new Slider("forward", "Область трапки", "Смещение вперёд", 0, 4, 0, " бл."),
                new Slider("opacity", "Шейдер контура", "Непрозрачность", 0, 100, 82, "%"),
                new Slider("glow", "Шейдер контура", "Свечение", 0, 100, 65, "%"),
                new Slider("speed", "Шейдер контура", "Скорость волны", 0, 200, 100, "%"),
                new Slider("plateRadius", "Пласт", "Блоков от центра", 1, 4, 2, " бл."),
                new Slider("plateDistance", "Пласт", "Отступ стены", 1, 4, 2, " бл."));
    }

    static Tool identify(ItemStack stack) {
        if (stack.isEmpty() || stack.getComponentsPatch().isEmpty()) return null;
        var name = stack.getCustomName();
        if (name == null) name = stack.getItemName();
        String label = ChatFormatting.stripFormatting(name.getString());
        if (label == null) return null;
        for (Tool tool : TOOLS) {
            if ((tool.material == null || stack.is(tool.material)) && tool.pattern.matcher(label).find()) return tool;
        }
        return null;
    }

    public Held held(Minecraft client) {
        LocalPlayer p = client.player;
        if (!enabled() || p == null || client.level == null || !p.isAlive() || p.isSpectator()
                || client.gui.screen() != null || client.gui.overlay() != null) return null;
        var main = p.getMainHandItem();
        var first = identify(main);
        if (first != null && !p.getCooldowns().isOnCooldown(main)) return new Held(first, false);
        var off = p.getOffhandItem();
        var second = identify(off);
        if (second != null && !p.getCooldowns().isOnCooldown(off)) return new Held(second, false);
        if (first != null) return new Held(first, true);
        return second == null ? null : new Held(second, true);
    }

    public static boolean horizontalPlate(LocalPlayer player) { return Math.abs(player.getXRot()) >= 45; }

    Preview preview(Minecraft client) {
        if (value(2) == 0) return null;
        Held held = held(client);
        if (held == null || held.cooling()) return null;
        var player = client.player;
        var feet = player.blockPosition();
        var facing = player.getDirection();
        double floor = (player.onGround() ? player.getY() : feet.getY()) + .021;
        double x = feet.getX() + .5, z = feet.getZ() + .5;
        Tool tool = held.tool();
        return switch (tool) {
            case TRAP -> shape(tool, x + facing.getStepX() * value(1), floor, z + facing.getStepZ() * value(1),
                    value(0) + .5f, false, Direction.Axis.Y);
            case PLATE -> horizontalPlate(player)
                    ? shape(tool, x, player.getXRot() > 0 ? floor : feet.getY() + 2.98, z, value(5) + .5f, false, Direction.Axis.Y)
                    : shape(tool, x + facing.getStepX() * value(6), feet.getY() + 1.5, z + facing.getStepZ() * value(6),
                            value(5) + .5f, false, facing.getAxis());
            case DUST, DISORIENTATION -> shape(tool, player.getX(), floor, player.getZ(), 10, true, Direction.Axis.Y);
            case SNOWBALL -> {
                boolean worldChanged = lastLevel.get() != client.level;
                if (worldChanged || lastThrowTick != player.tickCount) {
                    if (worldChanged) lastLevel = new WeakReference<>(client.level);
                    lastThrowTick = player.tickCount;
                    snowImpact = estimateSnowImpact(client.level, player);
                }
                yield snowImpact == null ? null : shape(tool, snowImpact.x, snowImpact.y + .025, snowImpact.z,
                        7, true, Direction.Axis.Y);
            }
            default -> null;
        };
    }

    private Preview shape(Tool tool, double x, double y, double z, float radius, boolean ring, Direction.Axis normal) {
        return new Preview(x, y, z, radius, value(2) * .01f, value(3) * .01f, value(4) * .01f, tool.color(), ring, normal);
    }

    // Predict the centre of a throw, without vanilla's random spread. Clip entities only up to the nearest block.
    private static Vec3 estimateSnowImpact(ClientLevel level, LocalPlayer player) {
        Vec3 pos = player.getEyePosition().add(0, -.1, 0);
        Vec3 motion = player.getKnownMovement();
        Vec3 velocity = player.getLookAngle().scale(1.5).add(motion.x, player.onGround() ? 0 : motion.y, motion.z);
        for (int tick = 0; tick < 160; tick++) {
            var block = BlockPos.containing(pos);
            if (!level.hasChunkAt(block) || block.getY() < level.getMinY()) break;
            float drag = level.getFluidState(block).is(FluidTags.WATER) ? .8f : .99f;
            velocity = velocity.add(0, -.03, 0).scale(drag);
            Vec3 next = pos.add(velocity);
            if (!level.hasChunkAt(BlockPos.containing(next))) break;
            var hit = level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            Vec3 end = hit.getLocation();
            var entity = ProjectileUtil.getEntityHitResult(level, player, pos, end, new AABB(pos, end).inflate(.32),
                    e -> e.isPickable() && !e.isSpectator() && !e.isPassengerOfSameVehicle(player), .3f);
            if (entity != null) return entity.getLocation();
            if (hit.getType() != HitResult.Type.MISS) return end;
            pos = next;
        }
        return null;
    }
}
