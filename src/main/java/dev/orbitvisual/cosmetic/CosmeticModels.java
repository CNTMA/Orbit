package dev.orbitvisual.cosmetic;

import dev.orbitvisual.module.Cosmetics.Piece;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Local model coordinates use vanilla pixels, with +Y down and -Z forward. */
public final class CosmeticModels {
    private static final float RAD = (float) Math.PI / 180;
    private static final String[] LEGS = {"front_l", "front_r", "hind_l", "hind_r"};

    private CosmeticModels() {}

    public static ModelPart create(Piece piece) {
        return switch (piece) {
            case WINGS -> createWings();
            case HAT -> createHat();
            case CAT -> createCat();
            case DRAGON_WINGS -> DragonWingsModel.create();
            case STAR_HAT -> StarHatModel.create();
            case FOX -> FoxModel.create();
            case MONARCH_WINGS, CLOCKWORK_WINGS, CRYSTAL_FAN, ASTRAL_CAPE, EXPLORER_PACK, LUNA_MOTH -> BackCollection.create(piece);
            case AURORA_CROWN, AVIATOR_GOGGLES, KITSUNE_MASK, AXOLOTL_HOOD, ORBIT_HALO, PIRATE_TRICORN -> HeadCollection.create(piece);
            case RED_PANDA, SNOW_OWL, POCKET_GOLEM, JELLYFISH, TURTLE, BABY_DRAGON -> PetCollection.create(piece);
        };
    }

    public static void animate(Piece piece, ModelPart model, float time, float walk, float stance) {
        switch (piece) {
            case WINGS -> poseWings(model, time, walk, stance);
            case HAT -> poseHat(model, time, walk);
            case CAT -> poseCat(model, time, walk, stance);
            case DRAGON_WINGS -> DragonWingsModel.animate(model, time, walk, stance);
            case STAR_HAT -> StarHatModel.animate(model, time, walk);
            case FOX -> FoxModel.animate(model, time, walk, stance);
            case MONARCH_WINGS, CLOCKWORK_WINGS, CRYSTAL_FAN, ASTRAL_CAPE, EXPLORER_PACK, LUNA_MOTH ->
                    BackCollection.animate(piece, model, time, walk, stance);
            case AURORA_CROWN, AVIATOR_GOGGLES, KITSUNE_MASK, AXOLOTL_HOOD, ORBIT_HALO, PIRATE_TRICORN ->
                    HeadCollection.animate(piece, model, time, walk);
            case RED_PANDA, SNOW_OWL, POCKET_GOLEM, JELLYFISH, TURTLE, BABY_DRAGON ->
                    PetCollection.animate(piece, model, time, walk, stance);
        }
    }

    private static float sin(float n) { return (float) Math.sin(n); }

    static PartPose pose(float x, float y, float z, float pitch, float yaw, float roll) {
        return PartPose.offsetAndRotation(x, y, z, pitch * RAD, yaw * RAD, roll * RAD);
    }

    static PartDefinition joint(PartDefinition parent, String name, PartPose local) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create(), local);
    }

    // Each material occupies a 64-pixel square. Vanilla's box unwrap remains
    // inside that square on all six faces, including narrow feather shafts.
    static CubeListBuilder box(CubeListBuilder mesh, int material, float x, float y, float z,
                                       float width, float height, float depth) {
        return mesh.texOffs((material % 4) * 64, (material / 4) * 64)
                .addBox(x, y, z, width, height, depth);
    }

    private static void box(PartDefinition node, String name, int material, float x, float y, float z,
                            float width, float height, float depth) {
        node.addOrReplaceChild(name, box(CubeListBuilder.create(), material, x, y, z, width, height, depth), PartPose.ZERO);
    }

    private static PartDefinition feather(PartDefinition node, String name, PartPose at, float width, float length,
                                          float thick, int material) {
        CubeListBuilder blade = CubeListBuilder.create();
        box(blade, material, -width * 0.39f, -0.5f, -thick / 2, width * 0.78f, length * 0.32f + 0.5f, thick);
        box(blade, material, -width / 2, length * 0.32f, -thick / 2, width, length * 0.36f, thick);
        box(blade, material, -width * 0.36f, length * 0.68f, -thick * 0.47f, width * 0.72f, length * 0.21f, thick * 0.94f);
        box(blade, material, -width * 0.17f, length * 0.89f, -thick * 0.42f, width * 0.34f, length * 0.11f, thick * 0.84f);
        box(blade, 4, -0.18f, 0, thick / 2 - 0.01f, 0.36f, length * 0.74f, 0.13f);
        return node.addOrReplaceChild(name, blade, at);
    }

    public static ModelPart createWings() {
        PartDefinition root = new MeshDefinition().getRoot();
        for (int side : new int[]{-1, 1}) {
            PartDefinition shoulder = joint(root, side < 0 ? "left" : "right", pose(side * 1.65f, 0, 0, 7, -side * 13, 0));
            PartDefinition fan = joint(shoulder, "fan", pose(side * 4.0f, -2.0f, 1.15f, 0, -side * 6, 0));
            // Flight feathers form a broad fan. The outer primaries turn upward
            // past the leading edge and the inner secondaries hang toward the hip.
            for (int i = 0; i < 9; i++) {
                float x = side * (i * 1.88f);
                float y = -i * 0.9f;
                float angle = 20 + i * 7.1f + Math.max(0, i - 5) * 13;
                feather(fan, "primary" + i, pose(x, y, i * 0.14f, 4 + i * 0.7f, 0, -side * angle),
                        3.85f - i * 0.07f, 14.4f - i * 0.30f, 0.92f, i % 2 == 0 ? 1 : 2);
            }
            for (int i = 0; i < 7; i++) {
                float angle = 34 + i * 10;
                feather(fan, "covert" + i, pose(side * (0.25f + i * 2.12f), -0.85f - i * 1.0f,
                                1.15f + i * 0.15f, 4, 0, -side * angle),
                        3.65f, 8.6f - i * 0.30f, 0.97f, i % 3 == 1 ? 3 : 0);
            }
            for (int i = 0; i < 6; i++) {
                feather(shoulder, "mantle" + i, pose(side * (0.15f + 2.32f * i), 0.4f - 1.45f * i,
                                2.0f + i * 0.15f, 5, 0, -side * (27 + i * 12)),
                        4.15f - i * 0.17f, 7.9f - i * 0.45f, 1.05f, i % 3 == 1 ? 3 : 0);
            }
        }
        return root.bake(256, 256);
    }

    public static void poseWings(ModelPart model, float time, float walk, float flying) {
        float beat = time * (0.092f + flying * 0.18f);
        float breadth = 0.11f + walk * 0.09f + flying * 0.37f;
        for (int i = 0; i < 2; i++) {
            int side = i == 0 ? -1 : 1;
            ModelPart shoulder = model.getChild(i == 0 ? "left" : "right");
            shoulder.yRot = -side * (0.22f + breadth * sin(beat));
            shoulder.zRot = side * ((0.039f + flying * 0.12f) * sin(beat - 0.8f) - flying * 0.10f);
            shoulder.xRot = 0.12f + (0.022f + walk * 0.05f) * sin(beat + 0.65f);
            ModelPart fan = shoulder.getChild("fan");
            fan.yRot = -side * (0.13f + breadth * 0.74f * sin(beat - 0.83f));
            fan.zRot = side * (0.065f + breadth * 0.28f) * sin(beat - 1.24f);
        }
    }

    /** Three abutting cuboids cut the four square corners off each cloth or fur tier. */
    static void tier(CubeListBuilder mesh, int material, float x, float y, float z,
                             float width, float height, float depth, float corner) {
        box(mesh, material, x - width / 2, y, z - depth / 2 + corner, width, height, depth - corner * 2);
        box(mesh, material, x - width / 2 + corner, y, z - depth / 2, width - corner * 2, height, corner);
        box(mesh, material, x - width / 2 + corner, y, z + depth / 2 - corner, width - corner * 2, height, corner);
    }

    public static ModelPart createHat() {
        PartDefinition root = new MeshDefinition().getRoot();
        CubeListBuilder brim = CubeListBuilder.create();
        tier(brim, 2, 0, 1.03f, 0, 9.64f, 0.44f, 9.64f, 0.55f);
        tier(brim, 0, 0, -1.12f, 0, 9.85f, 2.15f, 9.85f, 0.55f);
        tier(brim, 1, 0, -1.50f, 0, 9.40f, 0.38f, 9.40f, 0.58f);
        for (int i = 0; i < 6; i++) {
            float p = -3.64f + i * 1.4f;
            box(brim, i % 2, p, 0.53f + (i % 3) * 0.17f, -4.98f, 0.90f, 0.75f, 0.35f);
            box(brim, (i + 1) % 2, p, -1.25f + (i % 3) * 0.17f, 4.71f, 0.95f, 0.87f, 0.35f);
        }
        root.addOrReplaceChild("brim", brim, PartPose.ZERO);
        CubeListBuilder crown = CubeListBuilder.create();
        tier(crown, 3, 0, -2.9f, 0, 8.9f, 1.65f, 8.9f, 0.68f);
        tier(crown, 4, 0.14f, -4.20f, 0, 8.10f, 1.36f, 8.0f, 0.76f);
        tier(crown, 3, 0.40f, -5.42f, 0, 7.05f, 1.26f, 6.84f, 0.72f);
        root.addOrReplaceChild("crown", crown, PartPose.ZERO);
        CubeListBuilder cloth = CubeListBuilder.create();
        tier(cloth, 4, 0, -1.77f, 0, 6.12f, 2.08f, 6.1f, 0.68f);
        tier(cloth, 3, 0.08f, -3.46f, 0, 5.08f, 1.76f, 4.95f, 0.61f);
        tier(cloth, 4, 0.16f, -4.62f, 0, 4.14f, 1.25f, 4.01f, 0.50f);
        PartDefinition fold = root.addOrReplaceChild("fold", cloth, pose(0.65f, -4.96f, 0, -6, 0, 27));
        CubeListBuilder tip = CubeListBuilder.create();
        tier(tip, 3, 0, -2.0f, 0, 3.44f, 2.31f, 3.30f, 0.46f);
        tier(tip, 5, 0.11f, -3.85f, 0, 2.31f, 1.95f, 2.3f, 0.34f);
        PartDefinition droop = fold.addOrReplaceChild("droop", tip, pose(0.1f, -4.0f, 0, 6, 0, 74));
        CubeListBuilder pom = CubeListBuilder.create();
        box(pom, 5, -0.59f, -1.40f, -0.59f, 1.18f, 1.64f, 1.18f);
        tier(pom, 0, 0, -4.12f, 0, 3.46f, 2.13f, 3.52f, 0.49f);
        tier(pom, 1, 0, -4.67f, 0, 2.48f, 0.55f, 2.62f, 0.36f);
        tier(pom, 2, 0, -1.99f, 0, 2.62f, 0.70f, 2.70f, 0.28f);
        droop.addOrReplaceChild("pom", pom, pose(0.12f, -3.62f, 0, 0, 0, 45));
        return root.bake(256, 256);
    }

    public static void poseHat(ModelPart model, float time, float walk) {
        ModelPart fold = model.getChild("fold");
        ModelPart droop = fold.getChild("droop");
        ModelPart pom = droop.getChild("pom");
        float gait = time * 0.43f;
        fold.zRot = RAD * 27 + 0.028f * sin(time * 0.069f) + walk * 0.067f * sin(gait);
        droop.zRot = RAD * 74 + 0.052f * sin(time * 0.069f - 0.7f) + walk * 0.13f * sin(gait - 0.63f);
        pom.zRot = RAD * 45 + 0.061f * sin(time * 0.069f - 1.2f) + walk * 0.18f * sin(gait - 1.14f);
        pom.xRot = 0.05f * sin(time * 0.057f) + walk * 0.12f * sin(gait - 0.2f);
    }

    public static ModelPart createCat() {
        PartDefinition root = new MeshDefinition().getRoot();
        CubeListBuilder chest = CubeListBuilder.create();
        tier(chest, 0, 0, -2.35f, 0, 5.35f, 4.12f, 8.6f, 0.68f);
        tier(chest, 1, 0, 1.77f, 0, 4.5f, 0.68f, 7.72f, 0.6f);
        box(chest, 2, -1.58f, -1.9f, -4.43f, 3.16f, 3.24f, 0.65f);
        box(chest, 3, -0.98f, 1.29f, -4.39f, 1.96f, 0.81f, 0.55f);
        for (int i = 0; i < 3; i++) {
            float z = -2.30f + i * 2.15f;
            box(chest, 4, -2.20f, -2.46f, z, 4.40f, 0.12f, 0.79f);
            for (int side : new int[]{-1, 1}) {
                box(chest, 4, side * 2.69f - 0.075f, -1.91f, z + 0.19f, 0.15f, 1.72f - i * 0.18f, 0.69f);
            }
        }
        root.addOrReplaceChild("body", chest, PartPose.offset(0, -5.08f, 0));
        CubeListBuilder face = CubeListBuilder.create();
        tier(face, 0, 0, -3.1f, -1.65f, 6.35f, 4.84f, 5.06f, 0.53f);
        tier(face, 1, 0, -3.55f, -1.52f, 5.39f, 0.47f, 4.21f, 0.49f);
        tier(face, 2, 0, 1.70f, -1.48f, 4.75f, 0.56f, 4.16f, 0.4f);
        for (int i = -1; i <= 1; i++) {
            box(face, 4, i * 0.85f - 0.22f, -3.08f, -4.216f,
                    0.45f, i == 0 ? 1.18f : 0.72f, 0.14f);
        }
        box(face, 3, -1.60f, 0.14f, -4.56f, 1.59f, 1.03f, 0.62f);
        box(face, 3, 0.01f, 0.14f, -4.56f, 1.59f, 1.03f, 0.62f);
        box(face, 7, -0.48f, -0.08f, -4.75f, 0.96f, 0.51f, 0.45f);
        box(face, 6, -0.15f, 0.43f, -4.61f, 0.3f, 0.39f, 0.19f);
        PartDefinition head = root.addOrReplaceChild("head", face, PartPose.offset(0, -7.86f, -2.89f));
        for (int side : new int[]{-1, 1}) {
            CubeListBuilder ear = CubeListBuilder.create();
            box(ear, 0, -1.2f, -1.27f, -0.78f, 2.4f, 1.60f, 1.66f);
            box(ear, 4, -0.83f, -2.28f, -0.66f, 1.66f, 1.02f, 1.42f);
            box(ear, 4, -0.42f, -2.88f, -0.47f, 0.84f, 0.62f, 1.06f);
            box(ear, 7, -0.65f, -1.22f, -0.85f, 1.30f, 1.20f, 0.16f);
            box(ear, 7, -0.29f, -1.79f, -0.71f, 0.58f, 0.63f, 0.15f);
            head.addOrReplaceChild(side < 0 ? "ear_l" : "ear_r", ear, pose(side * 2.03f, -2.96f, -1.67f, 2, 0, side * 12));
            CubeListBuilder eye = CubeListBuilder.create();
            box(eye, 6, -0.72f, -0.66f, -0.12f, 1.44f, 1.32f, 0.26f);
            box(eye, 8, -0.58f, -0.43f, -0.19f, 1.16f, 0.99f, 0.10f);
            box(eye, 6, -0.21f, -0.49f, -0.25f, 0.42f, 1.02f, 0.09f);
            box(eye, 3, -0.29f, -0.46f, -0.32f, 0.34f, 0.30f, 0.09f);
            head.addOrReplaceChild(side < 0 ? "eye_l" : "eye_r", eye, PartPose.offset(side * 1.57f, -0.88f, -4.22f));
            for (int i = 0; i < 2; i++) {
                CubeListBuilder whisker = box(CubeListBuilder.create(), 9, side < 0 ? -2.30f : 0,
                        -0.079f, -0.08f, 2.30f, 0.158f, 0.16f);
                head.addOrReplaceChild("whisker" + side + i, whisker,
                        pose(side * 1.43f, 0.45f + i * 0.42f, -4.39f, 0, -side * 11, side * (i == 0 ? -7 : 10)));
            }
        }
        for (int i = 0; i < LEGS.length; i++) {
            boolean hind = i >= 2;
            CubeListBuilder paw = CubeListBuilder.create();
            box(paw, hind ? 1 : 0, -0.80f, -0.09f, -0.76f, 1.60f, 2.84f, 1.55f);
            box(paw, 2, -0.77f, 2.75f, -0.72f, 1.54f, 0.94f, 1.48f);
            box(paw, 3, -0.87f, 3.56f, -1.13f, 1.74f, 0.69f, 1.92f);
            root.addOrReplaceChild(LEGS[i], paw, PartPose.offset(i % 2 == 0 ? -1.7f : 1.7f, -4.25f, hind ? 2.72f : -2.84f));
        }
        CubeListBuilder base = CubeListBuilder.create();
        box(base, 0, -0.84f, -3.41f, -0.8f, 1.68f, 3.66f, 1.6f);
        box(base, 4, -0.86f, -2.67f, -0.82f, 1.72f, 0.69f, 1.64f);
        PartDefinition tail = root.addOrReplaceChild("tail", base, pose(0, -5.65f, 3.93f, -58, 0, 6));
        CubeListBuilder middle = CubeListBuilder.create();
        box(middle, 0, -0.74f, -3.61f, -0.72f, 1.48f, 3.85f, 1.44f);
        box(middle, 4, -0.77f, -2.36f, -0.75f, 1.54f, 0.81f, 1.50f);
        PartDefinition curl = tail.addOrReplaceChild("curl", middle, pose(0, -3.34f, 0, 32, 0, 9));
        CubeListBuilder tip = CubeListBuilder.create();
        box(tip, 4, -0.62f, -1.38f, -0.63f, 1.24f, 1.55f, 1.26f);
        box(tip, 3, -0.57f, -2.78f, -0.56f, 1.14f, 1.40f, 1.12f);
        curl.addOrReplaceChild("tip", tip, pose(0, -3.56f, 0, 46, 0, 14));
        return root.bake(256, 256);
    }

    public static void poseCat(ModelPart model, float time, float walk, float sitting) {
        float cadence = time * 0.51f;
        float breathing = sin(time * 0.085f);
        float step = walk * (1 - sitting);
        ModelPart body = model.getChild("body");
        body.y = -5.08f + sitting * 1.35f + breathing * 0.10f - step * Math.abs(sin(cadence)) * 0.38f;
        body.xRot = -0.17f * sitting;
        ModelPart head = model.getChild("head");
        head.y = -7.86f + sitting * 0.45f + breathing * 0.09f - step * Math.abs(sin(cadence)) * 0.23f;
        head.xRot = -0.026f + sin(time * 0.072f) * 0.060f + step * sin(cadence * 2) * 0.049f;
        head.yRot = sin(time * 0.049f) * (0.18f - 0.07f * step);
        head.zRot = sin(time * 0.039f + 1.3f) * 0.06f;
        float blinkPhase = Math.floorMod((int) Math.floor(time), 103) + (time - (float) Math.floor(time));
        float eyeOpening = Math.max(0.13f, Math.min(1, Math.abs(blinkPhase - 4.6f) / 2.15f));
        head.getChild("eye_l").yScale = eyeOpening;
        head.getChild("eye_r").yScale = eyeOpening;
        float twitch = Math.max(0, sin(time * 0.151f) - 0.82f);
        head.getChild("ear_l").zRot = -12 * RAD - twitch * 1.17f;
        head.getChild("ear_r").zRot = 12 * RAD + twitch * 0.45f;
        for (int i = 0; i < LEGS.length; i++) {
            ModelPart leg = model.getChild(LEGS[i]);
            boolean hind = i >= 2;
            float stride = (i == 0 || i == 3 ? 1 : -1) * sin(cadence);
            leg.xRot = step * stride * 0.72f - (hind ? 0.99f : 0.10f) * sitting;
            leg.y = -4.25f + sitting * (hind ? 1.80f : 0.2f) - step * Math.max(0, stride) * 0.39f;
        }
        ModelPart tail = model.getChild("tail");
        ModelPart curl = tail.getChild("curl");
        ModelPart tip = curl.getChild("tip");
        tail.xRot = (-58 + sitting * 18) * RAD + sin(time * 0.09f) * 0.07f;
        tail.zRot = sin(time * 0.108f) * (0.27f + 0.13f * walk);
        curl.zRot = 0.23f + sin(time * 0.108f - 0.65f) * 0.29f;
        tip.zRot = 0.31f + sin(time * 0.108f - 1.12f) * 0.33f;
        tail.y = -5.65f + sitting * 1.32f;
    }
}
