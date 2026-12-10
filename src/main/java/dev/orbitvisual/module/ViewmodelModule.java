package dev.orbitvisual.module;

import java.nio.file.Path;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class ViewmodelModule extends SliderModule {
    public ViewmodelModule(Path path) {
        super(path, "viewmodel", "Viewmodel",
                new Slider("leftX", "Левая рука", "По горизонтали", -60, 60, 0, " см"),
                new Slider("leftY", "Левая рука", "По вертикали", -45, 45, 0, " см"),
                new Slider("leftZ", "Левая рука", "Дальше / ближе", -45, 45, 0, " см"),
                new Slider("rightX", "Правая рука", "По горизонтали", -60, 60, 0, " см"),
                new Slider("rightY", "Правая рука", "По вертикали", -45, 45, 0, " см"),
                new Slider("rightZ", "Правая рука", "Дальше / ближе", -45, 45, 0, " см"));
    }

    public void translate(Matrix4f pose, HumanoidArm arm) {
        int i = arm == HumanoidArm.LEFT ? 0 : 3;
        // The parent already contains the inverse camera rotation. Append in hand/view space.
        pose.translate(value(i) * .01f, value(i + 1) * .01f, value(i + 2) * .01f);
    }

    public void mapArmDifference(Matrix4f handBasis, HumanoidArm mainArm, Vector3f out) {
        int main = mainArm == HumanoidArm.LEFT ? 0 : 3, other = 3 - main;
        handBasis.transformDirection((value(other) - value(main)) * .01f,
                (value(other + 1) - value(main + 1)) * .01f,
                (value(other + 2) - value(main + 2)) * .01f, out);
    }
}
