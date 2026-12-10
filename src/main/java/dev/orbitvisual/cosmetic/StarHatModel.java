package dev.orbitvisual.cosmetic;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

import static dev.orbitvisual.cosmetic.CosmeticModels.*;

final class StarHatModel {
    static ModelPart create() {
        var root = new MeshDefinition().getRoot();
        var brim = CubeListBuilder.create();
        tier(brim, 1, 0, -.10f, 0, 15.1f, .52f, 14.5f, 2.85f);
        tier(brim, 3, 0, -.24f, 0, 14.85f, .19f, 14.27f, 2.80f);
        tier(brim, 0, 0, -.61f, 0, 13.95f, .39f, 13.40f, 2.58f);
        root.addOrReplaceChild("brim", brim, PartPose.ZERO);
        var fabric = CubeListBuilder.create();
        tier(fabric, 0, 0, -2.52f, 0, 9.34f, 2.06f, 9.10f, 1.52f);
        tier(fabric, 2, 0, -2.57f, 0, 9.54f, 1.22f, 9.34f, 1.62f);
        tier(fabric, 3, 0, -1.55f, 0, 9.58f, .22f, 9.36f, 1.64f);
        tier(fabric, 0, .13f, -4.55f, .05f, 8.29f, 2.08f, 8.08f, 1.45f);
        tier(fabric, 0, .37f, -6.48f, .18f, 7.07f, 2.0f, 6.85f, 1.22f);
        tier(fabric, 1, .63f, -8.16f, .24f, 5.84f, 1.76f, 5.64f, 1.06f);
        var crown = root.addOrReplaceChild("crown", fabric, PartPose.ZERO);
        jewel(crown, "sapphire", 0, -1.92f, -4.76f, 1.3f, 5);
        jewel(crown, "front_star", -1.75f, -3.64f, -4.04f, .9f, 4);
        jewel(crown, "high_star", .92f, -5.66f, -3.28f, .72f, 3);
        jewel(crown, "back_star", -1.04f, -4.89f, 3.64f, .92f, 3);
        var sweep = CubeListBuilder.create();
        tier(sweep, 0, .13f, -1.85f, 0, 4.86f, 2.09f, 4.61f, .95f);
        tier(sweep, 1, .42f, -3.39f, .13f, 3.89f, 1.78f, 3.64f, .78f);
        tier(sweep, 0, .71f, -4.67f, .23f, 2.91f, 1.55f, 2.73f, .56f);
        var point = crown.addOrReplaceChild("point", sweep, pose(.75f,-7.95f,.25f,8,2,18));
        var tip = CubeListBuilder.create();
        tier(tip, 1, 0, -1.48f, 0, 2.04f, 1.68f, 1.87f, .4f);
        tier(tip, 3, .18f, -2.36f, .06f, 1.32f, 1.04f, 1.17f, .22f);
        var hook = point.addOrReplaceChild("hook", tip, pose(.78f,-4.55f,.23f,4,0,34));
        var charm = CubeListBuilder.create();
        box(charm, 3, -.10f, -.06f, -.10f, .2f, 2.1f, .2f);
        // A stepped crescent with two inward horns and a pale highlight on its outer limb.
        box(charm, 4, -.49f, 1.90f, -.24f, 1.44f, .34f, .49f);
        box(charm, 3, -.91f, 2.18f, -.24f, .90f, .51f, .49f);
        box(charm, 4, -1.10f, 2.58f, -.24f, .78f, .79f, .49f);
        box(charm, 3, -.93f, 3.27f, -.24f, 1.06f, .48f, .49f);
        box(charm, 4, -.49f, 3.67f, -.24f, 1.49f, .32f, .49f);
        hook.addOrReplaceChild("moon", charm, PartPose.offset(.22f,-2.31f,-.35f));
        return root.bake(256,256);
    }

    private static void jewel(PartDefinition parent,String name,float x,float y,float z,float size,int material) {
        var mesh = CubeListBuilder.create();
        box(mesh, 3, -size, -.17f*size, -.13f, size*2, size*.34f,.3f);
        box(mesh, 4, -.16f*size, -size, -.13f, size*.32f, size*2,.3f);
        box(mesh, material, -.345f*size, -.345f*size, -.22f, size*.69f, size*.69f,.5f);
        parent.addOrReplaceChild(name, mesh, PartPose.offset(x,y,z));
    }

    static void animate(ModelPart root,float time,float walk) {
        float sway = (float)Math.sin(time*.095f), step = (float)Math.sin(time*.37f)*walk;
        var point=root.getChild("crown").getChild("point");
        point.zRot=.30f+sway*.074f+step*.055f;
        point.xRot=.12f+.042f*(float)Math.cos(time*.095f) + .043f*walk;
        var hook=point.getChild("hook");
        hook.zRot=.60f+.13f*(float)Math.sin(time*.095f-.64f)+step*.06f;
        var moon=hook.getChild("moon");
        moon.zRot=-point.zRot-hook.zRot+.27f*(float)Math.sin(time*.13f-1.1f)+walk*.19f*(float)Math.sin(time*.37f-.85f);
        moon.yRot=.27f*(float)Math.sin(time*.079f);
        moon.xRot=-point.xRot+.14f*(float)Math.cos(time*.13f);
    }
}
