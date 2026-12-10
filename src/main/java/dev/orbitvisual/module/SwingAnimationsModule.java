package dev.orbitvisual.module;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwingAnimationType;
import org.joml.Quaternionf;

import java.nio.file.Path;
import java.util.Properties;

public final class SwingAnimationsModule extends SliderModule {
    public enum Mode {
        SMOOTH("Smooth"), UP("Up"), DOWN("Down"), BLOCK_HIT("BlockHit"), COOL("Cool");

        public final String label;
        Mode(String label) { this.label = label; }
    }

    private static final float RAD = (float) (Math.PI / 180);
    private Mode mode;

    public SwingAnimationsModule(Path path) {
        super(path, "swingAnimations", "SwingAnimations",
                new Slider("strength", "Взмах", "Интенсивность", 1, 10, 5, ""));
    }

    public Mode mode() { return mode == null ? Mode.SMOOTH : mode; }

    public void setMode(Mode next) {
        if (next != mode()) {
            mode = next;
            changed();
        }
    }

    public boolean applies(PlayerRenderState player, InteractionHand hand, ItemStack stack) {
        if (!enabled() || hand != InteractionHand.MAIN_HAND) return false;
        var swing = player.avatarRenderState.currentSwing;
        if (swing != null && swing.hand() == hand) return swing.animation().type() == SwingAnimationType.WHACK;
        return stack.getAttackAnimation().type() == SwingAnimationType.WHACK;
    }

    public void positionItem(PoseStack pose, HumanoidArm arm, float progress, float equip) {
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        boolean smooth = mode() == Mode.SMOOTH;
        pose.translate((smooth ? .5f : .72f) * side, -.5f - .6f * equip, smooth ? -.72f : -1f);
        pose.rotate(rotation(side, progress));
    }

    // A modeled hand already has a grip pose. Rotate around its wrist by the change since rest.
    public void swingHand(PoseStack pose, HumanoidArm arm, float progress) {
        if (progress <= 0 || progress >= 1) return;
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        var delta = rotation(side, progress).div(rotation(side, 0));
        pose.rotateAround(delta, side * .48f, -.47f, -.72f);
    }

    private Quaternionf rotation(int side, float progress) {
        float p = Math.clamp(progress, 0f, 1f);
        float arc = (float) Math.sin(Math.PI * p);
        float power = value(0) * 10f;
        float beat = power * arc;
        var q = new Quaternionf();
        if (mode() != Mode.SMOOTH) q.rotationX(20 * RAD);
        return switch (mode()) {
            case DOWN -> q.rotateY(RAD * side * 90).rotateZ(RAD * side * -70).rotateX(RAD * (-75 - beat));
            case UP -> q.rotateY(RAD * side * 90).rotateZ(RAD * side * -65).rotateX(RAD * (-65 + beat));
            case BLOCK_HIT -> q.rotateY(RAD * side * 90).rotateZ(RAD * side * -75)
                    .rotateX(RAD * (-45 - beat)).rotateY(RAD * side * beat * .5f);
            case COOL -> q.rotateY(RAD * side * -90).rotateZ(RAD * side * 60)
                    .rotateX(RAD * 30).rotateZ(RAD * side * beat);
            case SMOOTH -> {
                float strength = power / 80f;
                float swing = arc * arc * strength;
                float twist = (float) Math.sin(Math.PI * p * p) * strength;
                yield q.rotateY(RAD * side * (45 - 20 * twist)).rotateZ(RAD * side * -22 * swing)
                        .rotateX(RAD * -85 * swing).rotateY(RAD * side * -45);
            }
        };
    }

    @Override protected void readOptions(Properties p) {
        super.readOptions(p);
        try { mode = Mode.valueOf(read(p, "mode", Mode.SMOOTH.name())); }
        catch (IllegalArgumentException ignored) { mode = Mode.SMOOTH; }
    }

    @Override protected void writeOptions(Properties p) {
        super.writeOptions(p);
        put(p, "mode", mode().name());
    }
}
