package dev.orbitvisual.hmi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Supplier;
import org.joml.Matrix4f;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;

final class HmiTransforms {
    private HmiTransforms() {}

    static void install(LuaTable globals, LuaTable matrices, Supplier<HmiModelPose> currentModel) {
        var animator = new LuaTable();
        globals.set("animator", animator);
        for (String name : new String[] {"moveX", "moveY", "moveZ", "rotateX", "rotateY", "rotateZ", "scale"}) {
            HmiLua.method(animator, name, args -> {
                var scratch = new PoseStack();
                transform(name, scratch, args, 4);
                currentModel.get().add(args.arg(2).checkint(), args.arg(3).checkint(), scratch.last().pose());
                return LuaValue.NONE;
            });
        }
        for (String name : new String[] {"moveX", "moveY", "moveZ", "rotateX", "rotateY", "rotateZ", "scale", "translate", "shear"}) {
            HmiLua.method(matrices, name, args -> {
                var pose = (PoseStack) args.arg(2).checkuserdata(PoseStack.class);
                transform(name, pose, args, 3);
                return LuaValue.NONE;
            });
        }

        var easings = new LuaTable();
        globals.set("Easings", easings);
        ease(easings, "easeInSine", x -> 1 - Math.cos(x * Math.PI / 2));
        ease(easings, "easeInOutSine", x -> (1 - Math.cos(Math.PI * x)) / 2);
        ease(easings, "easeInQuart", x -> x * x * x * x);
        ease(easings, "easeOutQuart", x -> 1 - Math.pow(1 - x, 4));
        ease(easings, "cubicEase", x -> x * x * (3 - 2 * x));
        double back = 1.70158f;
        ease(easings, "easeInBack", x -> (back + 1) * x * x * x - back * x * x);
        ease(easings, "easeOutBack", x -> 1 + (back + 1) * Math.pow(x - 1, 3) + back * Math.pow(x - 1, 2));
        double c = back * 1.525f;
        ease(easings, "easeInOutBack", x -> x < 0.5
                ? 2 * x * x * ((c + 1) * 2 * x - c)
                : (Math.pow(2 * x - 2, 2) * ((c + 1) * (2 * x - 2) + c) + 2) / 2);
        ease(easings, "easeInOutExpo", x -> x == 0 || x == 1 ? x :
                x < 0.5 ? Math.pow(2, 20 * x - 10) / 2 : (2 - Math.pow(2, -20 * x + 10)) / 2);
    }

    private static void transform(String name, PoseStack pose, Varargs args, int i) {
        float a = (float) args.arg(i).checkdouble();
        switch (name) {
            case "moveX" -> pose.translate(a, 0, 0);
            case "moveY" -> pose.translate(0, a, 0);
            case "moveZ" -> pose.translate(0, 0, a);
            case "rotateX", "rotateY", "rotateZ" -> {
                Axis axis = name.equals("rotateX") ? Axis.XP : name.equals("rotateY") ? Axis.YP : Axis.ZP;
                if (args.narg() == i) pose.rotateDegrees(axis, a);
                else pose.rotateAround(axis.rotationDegrees(a), (float) args.arg(i + 1).checkdouble(),
                        (float) args.arg(i + 2).checkdouble(), (float) args.arg(i + 3).checkdouble());
            }
            default -> {
                float b = (float) args.arg(i + 1).checkdouble(), c = (float) args.arg(i + 2).checkdouble();
                switch (name) {
                    case "scale" -> pose.scale(a, b, c);
                    case "translate" -> pose.translate(a, b, c);
                    case "shear" -> pose.last().pose().mul(new Matrix4f(1, a, a, 0, b, 1, b, 0, c, c, 1, 0, 0, 0, 0, 1));
                    default -> throw new IllegalStateException(name);
                }
            }
        }
    }

    private static void ease(LuaTable table, String name, DoubleUnaryOperator fn) {
        HmiLua.method(table, name, args -> LuaValue.valueOf(fn.applyAsDouble(args.arg(2).checkdouble())));
    }
}
