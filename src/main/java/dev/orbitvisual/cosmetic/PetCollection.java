package dev.orbitvisual.cosmetic;

import dev.orbitvisual.module.Cosmetics.Piece;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

import static dev.orbitvisual.cosmetic.CosmeticModels.box;
import static dev.orbitvisual.cosmetic.CosmeticModels.pose;
import static dev.orbitvisual.cosmetic.CosmeticModels.tier;

final class PetCollection {
    private static final String[] LEGS = {"front_l", "front_r", "hind_l", "hind_r"};
    private static final String[] WINGS = {"wing_l", "wing_r"};
    private static final String[] TENDRILS = {"silk0", "silk1", "silk2", "silk3", "silk4", "silk5", "silk6", "silk7"};

    private PetCollection() {}

    static ModelPart create(Piece piece) {
        var root = new MeshDefinition().getRoot();
        switch (piece) {
            case RED_PANDA -> panda(root);
            case SNOW_OWL -> owl(root);
            case POCKET_GOLEM -> golem(root);
            case JELLYFISH -> jelly(root);
            case TURTLE -> turtle(root);
            case BABY_DRAGON -> dragon(root);
            default -> throw new IllegalArgumentException("Unknown companion " + piece);
        }
        return root.bake(256, 256);
    }

    static void animate(Piece piece, ModelPart root, float time, float walk, float sit) {
        switch (piece) {
            case RED_PANDA -> {
                var body = root.getChild("body");
                body.y = -4.7f + .62f * sit + .12f * sin(time * .10f) - .32f * walk * Math.abs(sin(time * .56f));
                body.xRot = -.09f * sit;
                look(body.getChild("head"), time, .26f, -.06f + .10f * sin(time * .15f));
                var tail = body.getChild("tail");
                tail.yRot = .54f + .42f * sin(time * .13f) + .36f * sit;
                tail.xRot = .24f + .17f * sin(time * .14f);
                tail.getChild("tip").yRot = .24f + .44f * sin(time * .13f - .8f);
                stride(body, time * .56f, walk, .72f);
            }
            case SNOW_OWL -> {
                var body = root.getChild("body");
                float air = .30f + .70f * walk;
                body.y = -7.3f - air * (2.9f + 1.65f * sin(time * .22f));
                body.xRot = .16f * walk;
                var head = body.getChild("head");
                look(head, time, .62f, -.07f + .085f * sin(time * .15f));
                head.zRot = .19f * sin(time * .096f);
                for (int i = 0; i < WINGS.length; i++) {
                    int side = 2 * i - 1;
                    var wing = body.getChild(WINGS[i]);
                    wing.zRot = -side * (.28f + air * (1.01f + .67f * sin(time * .22f + .45f)));
                    wing.getChild("primaries").zRot = -side * (.16f + .42f * air * sin(time * .22f - .55f));
                }
            }
            case POCKET_GOLEM -> {
                var body = root.getChild("body");
                float step = sin(time * .42f);
                body.y = -6.2f - .46f * walk * Math.abs(step);
                body.zRot = .09f * walk * step;
                look(body.getChild("head"), time, .29f, .09f * sin(time * .12f));
                for (int i = 0; i < 2; i++) {
                    float side = 2 * i - 1;
                    var arm = body.getChild(i == 0 ? "arm_l" : "arm_r");
                    arm.xRot = side * walk * step * .69f;
                    arm.y = -3f + .22f * sin(time * .13f + side);
                    body.getChild(LEGS[i]).xRot = -side * walk * step * .62f;
                }
                var crystal = body.getChild("core");
                crystal.zRot = .7854f + .21f * sin(time * .13f);
                crystal.yScale = crystal.xScale = 1f + .17f * sin(time * .17f);
            }
            case JELLYFISH -> {
                var bell = root.getChild("bell");
                float pulse = sin(time * .18f);
                bell.y = -14f + 1.5f * sin(time * .18f - .7f) - 1.4f * walk;
                bell.yRot = .30f * sin(time * .066f);
                bell.xRot = -.16f * walk;
                bell.xScale = bell.zScale = 1 + .10f * pulse;
                bell.yScale = 1 - .10f * pulse;
                for (int i = 0; i < TENDRILS.length; i++) {
                    var silk = bell.getChild(TENDRILS[i]);
                    float phase = time * .16f + i * .79f;
                    silk.xRot = .20f * sin(phase) - .20f * walk;
                    silk.zRot = .27f * sin(phase + 1.1f);
                    var end = silk.getChild("tip");
                    end.xRot = .39f * sin(phase - .82f);
                    end.zRot = .25f * sin(phase + .34f);
                }
            }
            case TURTLE -> {
                var body = root.getChild("body");
                float step = sin(time * .38f);
                body.y = -2.3f + .09f * sin(time * .12f) - .22f * walk * Math.abs(step);
                body.zRot = walk * .063f * step;
                var head = body.getChild("head");
                look(head, time, .19f, .06f * sin(time * .13f));
                head.z = -4.9f + .70f * sit + .25f * sin(time * .11f);
                for (int i = 0; i < LEGS.length; i++) {
                    int side = (i % 2) * 2 - 1;
                    var leg = body.getChild(LEGS[i]);
                    leg.yRot = side * (.18f + (i < 2 ? 1f : -1f) * .53f * walk * step);
                    leg.zRot = -side * .09f * (1 + sin(time * .11f + i));
                }
            }
            case BABY_DRAGON -> {
                var body = root.getChild("body");
                float beat = sin(time * .24f);
                body.y = -5.15f - .3f * walk * Math.abs(sin(time * .57f)) + .15f * sin(time * .12f);
                var head = body.getChild("head");
                look(head, time, .31f, -.11f + .12f * sin(time * .17f));
                head.getChild("jaw").xRot = .04f + .24f * Math.max(0, sin(time * .12f));
                for (int i = 0; i < WINGS.length; i++) {
                    int side = 2 * i - 1;
                    var wing = body.getChild(WINGS[i]);
                    wing.zRot = side * (.32f + .43f * beat);
                    wing.yRot = -side * (.35f + .22f * sin(time * .24f - .65f));
                }
                var tail = body.getChild("tail");
                tail.yRot = .44f * sin(time * .115f);
                tail.getChild("tip").yRot = .53f * sin(time * .115f - .81f);
                stride(body, time * .57f, walk, .69f);
            }
            default -> throw new IllegalArgumentException("Unknown companion " + piece);
        }
    }

    private static float sin(float phase) { return (float) Math.sin(phase); }

    private static void look(ModelPart head, float time, float yaw, float pitch) {
        head.yRot = yaw * sin(time * .085f);
        head.xRot = pitch;
        float blink = Math.clamp(Math.abs((time + 13f) % 93f - 18f) / 1.75f, .10f, 1f);
        head.getChild("eye_l").yScale = head.getChild("eye_r").yScale = blink;
    }

    private static void stride(ModelPart body, float phase, float walk, float amplitude) {
        for (int i = 0; i < LEGS.length; i++) {
            body.getChild(LEGS[i]).xRot = (i == 0 || i == 3 ? 1 : -1) * sin(phase) * walk * amplitude;
        }
    }

    // Blocks are centered along X/Z; Y measures downwards from their top edge.
    private static void block(CubeListBuilder mesh, int mat, float x, float y, float z, float w, float h, float d) {
        box(mesh, mat, x - w / 2, y, z - d / 2, w, h, d);
    }

    private static PartDefinition attach(PartDefinition parent, String name, CubeListBuilder mesh, float x, float y, float z) {
        return parent.addOrReplaceChild(name, mesh, PartPose.offset(x,y,z));
    }

    private static void eyes(PartDefinition head, float x, float y, float z, float size, int iris, int pupil, int glint) {
        for (int side : new int[]{-1, 1}) {
            var eye = CubeListBuilder.create();
            block(eye, iris, 0, -.54f * size, 0, 1.08f * size, 1.12f * size, .24f);
            block(eye, pupil, -side * .08f * size, -.38f * size, -.16f, .55f * size, .88f * size, .12f);
            block(eye, glint, -.15f * size, -.42f * size, -.25f, .35f * size, .3f * size, .10f);
            attach(head, side < 0 ? "eye_l" : "eye_r", eye, side * x, y, z);
        }
    }

    private static void panda(PartDefinition root) {
        var fur = CubeListBuilder.create();
        tier(fur,0,0,-2.5f,0,6.65f,3.8f,8.5f,.8f);
        tier(fur,3,0,1.29f,0,5.95f,1.13f,7.85f,.73f);
        block(fur,1,0,-2.59f,.4f,3.8f,.14f,6.8f);
        var body = attach(root,"body",fur,0,-4.7f,0);
        var face = CubeListBuilder.create();
        tier(face,0,0,-2.8f,-.5f,7.0f,4.26f,4.9f,.62f);
        tier(face,2,0,1.35f,-.62f,5.64f,.9f,4.4f,.55f);
        for (int side : new int[]{-1,1}) {
            block(face,2,side*2.00f,-1.78f,-2.97f,1.85f,.76f,.30f);
            block(face,2,side*2.77f,.04f,-2.73f,1.45f,.68f,.57f);
            block(face,3,side*1.76f,-.67f,-3.04f,1.2f,1.22f,.3f);
            block(face,1,side*3.23f,.58f,-1.55f,.83f,.77f,1.41f);
        }
        block(face,2,0,.03f,-3.04f,2.52f,1.32f,1.16f);
        block(face,4,0,-.08f,-3.66f,1.08f,.50f,.46f);
        var head = attach(body,"head",face,0,-2.4f,-3.6f);
        eyes(head,1.81f,-.42f,-3.28f,1.04f,5,4,6);
        for (int side : new int[]{-1,1}) {
            var ear = CubeListBuilder.create();
            tier(ear,2,0,-1.73f,0,2.06f,1.97f,1.27f,.3f);
            block(ear,3,0,-1.35f,-.58f,1.46f,1.3f,.23f);
            block(ear,7,0,-1.03f,-.73f,.81f,.81f,.12f);
            head.addOrReplaceChild("ear"+side,ear,pose(side*2.62f,-2.02f,-.36f,0,0,side*14));
        }
        for (int i=0;i<4;i++) {
            var leg = CubeListBuilder.create();
            block(leg,3,0,0,0,1.99f,2.90f,2);
            block(leg,4,0,2.60f,-.19f,2.17f,.83f,2.64f);
            attach(body,LEGS[i],leg,(i%2*2-1)*1.97f,1.21f,i<2?-2.65f:2.47f);
        }
        var ringed = CubeListBuilder.create();
        for (int i=0;i<4;i++) tier(ringed,i%2,0,-1.61f,i*1.32f,3.28f,3.14f,1.37f,.30f);
        var tail = body.addOrReplaceChild("tail",ringed,pose(0,-.35f,4.32f,14,30,0));
        var tip = CubeListBuilder.create();
        for(int i=0;i<4;i++){
            float w=3.12f-i*.40f;
            tier(tip,i%2,0,-w*.5f,i*1.26f,w,w,1.30f,.29f);
        }
        attach(tail,"tip",tip,0,0,5.29f);
    }

    private static void owl(PartDefinition root) {
        var down = CubeListBuilder.create();
        tier(down,1,0,-2.18f,.25f,5.87f,4.98f,5.2f,.81f);
        tier(down,0,0,.25f,-.43f,5.06f,2.43f,5.18f,.73f);
        for(int i=0;i<3;i++) block(down,3,(i-1)*1.32f,.92f+Math.abs(i-1)*.52f,-3.01f,.69f,.31f,.16f);
        for(int side:new int[]{-1,1}) {
            block(down,4,side*1.16f,2.65f,.4f,.65f,.83f,.68f);
            block(down,4,side*1.16f,3.36f,-.10f,1.24f,.37f,1.57f);
        }
        var body=attach(root,"body",down,0,-7.3f,0);
        var mask=CubeListBuilder.create();
        tier(mask,0,0,-2.9f,0,7.21f,4.66f,5.32f,.83f);
        for(int side:new int[]{-1,1}){
            tier(mask,2,side*1.67f,-1.95f,-2.38f,2.86f,2.67f,.83f,.24f);
            block(mask,3,side*1.92f,-2.22f,-2.55f,1.72f,.31f,.52f);
        }
        block(mask,4,0,-.33f,-2.95f,1.00f,.72f,.95f);
        block(mask,5,0,.38f,-3.17f,.54f,.45f,.53f);
        var head=attach(body,"head",mask,0,-2.37f,-.62f);
        eyes(head,1.67f,-.72f,-2.86f,1.53f,6,5,7);
        for(int i=0;i<2;i++){
            int s=2*i-1;
            var upper=CubeListBuilder.create();
            tier(upper,1,0,-.50f,0,1.81f,3.50f,3.9f,.42f);
            var wing=attach(body,WINGS[i],upper,s*2.46f,-1.99f,.26f);
            var feathers=CubeListBuilder.create();
            for(int j=0;j<4;j++) {
                float z=-1.60f+j*.97f, len=3.46f+.45f*j;
                block(feathers,j%2,0,-.13f,z,1.09f,len,1.15f);
                block(feathers,3,s*.56f,len*.56f,z,.13f,.46f,.90f);
                block(feathers,2,0,len-.28f,z,.80f,.63f,.93f);
            }
            attach(wing,"primaries",feathers,0,2.44f,.13f);
        }
    }

    private static void golem(PartDefinition root) {
        var stone=CubeListBuilder.create();
        tier(stone,0,0,-3.59f,0,6.94f,4.37f,4.34f,.65f);
        tier(stone,1,0,.77f,0,5.26f,1.04f,3.85f,.48f);
        block(stone,2,0,-3.80f,.53f,5.55f,.37f,3.02f);
        block(stone,3,0,-2.56f,-2.28f,3.14f,2.74f,.44f);
        block(stone,7,-2.45f,-2.34f,-2.22f,.33f,2.30f,.21f);
        var body=attach(root,"body",stone,0,-6.2f,0);
        var heart=CubeListBuilder.create();
        block(heart,6,0,-.86f,0,1.72f,1.72f,.48f);
        block(heart,8,0,-.37f,-.29f,.72f,.74f,.18f);
        body.addOrReplaceChild("core",heart,pose(0,-1.23f,-2.64f,0,0,45));
        var face=CubeListBuilder.create();
        tier(face,1,0,-3.21f,0,4.87f,3.57f,3.92f,.44f);
        block(face,3,0,-1.96f,-1.96f,4.2f,1.14f,.38f);
        block(face,0,0,-.43f,-1.89f,1.37f,.55f,.42f);
        block(face,2,-1.27f,-3.44f,-.34f,1.79f,.51f,1.75f);
        var head=attach(body,"head",face,0,-3.24f,0);
        eyes(head,1.1f,-1.42f,-2.20f,.75f,6,8,8);
        var leaf=CubeListBuilder.create();
        block(leaf,2,0,-1.47f,0,.38f,1.75f,.36f);
        block(leaf,5,-.52f,-1.59f,0,1.00f,.53f,.52f);
        block(leaf,4,.63f,-1.81f,0,1.24f,.57f,.55f);
        head.addOrReplaceChild("sprout",leaf,pose(-1.22f,-3.26f,-.31f,-10,0,-14));
        for(int i=0;i<2;i++){
            int side=2*i-1;
            var fist=CubeListBuilder.create();
            block(fist,3,0,.15f,0,1.45f,2.53f,1.86f);
            tier(fist,0,0,-.46f,0,2.86f,1.88f,3.14f,.42f);
            tier(fist,1,0,2.23f,-.14f,2.87f,2.76f,3.11f,.43f);
            block(fist,6,side*1.4f,2.70f,0,.19f,.32f,1.61f);
            attach(body,side<0?"arm_l":"arm_r",fist,side*4.04f,-3f,0);
            var foot=CubeListBuilder.create();
            block(foot,3,0,0,0,1.66f,2.23f,1.98f);
            tier(foot,0,0,1.83f,-.36f,2.58f,2.48f,3.25f,.37f);
            attach(body,LEGS[i],foot,side*1.55f,1.69f,0);
        }
    }

    private static void jelly(PartDefinition root) {
        var glass=CubeListBuilder.create();
        tier(glass,1,0,-4.40f,0,3.87f,.88f,3.75f,.64f);
        tier(glass,0,0,-3.53f,0,6.13f,1.31f,5.86f,1.04f);
        tier(glass,2,0,-2.24f,0,7.70f,2.00f,7.05f,1.25f);
        tier(glass,3,0,-.25f,0,7.12f,1.23f,6.42f,1.06f);
        block(glass,1,-1.48f,-3.11f,-2.75f,1.12f,.40f,.48f);
        for(int side:new int[]{-1,1}){
            block(glass,4,side*1.24f,-1.49f,-3.55f,.58f,.78f,.15f);
            block(glass,1,side*1.24f-.12f,-1.53f,-3.65f,.29f,.26f,.10f);
            block(glass,5,side*2.10f,-.82f,-3.52f,.74f,.32f,.16f);
        }
        var bell=attach(root,"bell",glass,0,-14,0);
        for(int i=0;i<TENDRILS.length;i++){
            double a=2*Math.PI*i/TENDRILS.length;
            float length=i%2==0?3.23f:2.46f;
            var upper=CubeListBuilder.create();
            block(upper,i%2==0?5:3,0,-.25f,0,.97f,length+.36f,.92f);
            block(upper,1,0,.52f,0,1.07f,.42f,1.05f);
            var silk=attach(bell,TENDRILS[i],upper,(float)Math.cos(a)*2.59f,.69f,(float)Math.sin(a)*2.30f);
            var lower=CubeListBuilder.create();
            block(lower,6,0,-.12f,0,.67f,length+.12f,.65f);
            tier(lower,7,0,length-.15f,0,1.16f,.87f,1.13f,.20f);
            attach(silk,"tip",lower,0,length,0);
        }
    }

    private static void turtle(PartDefinition root) {
        var shell=CubeListBuilder.create();
        tier(shell,2,0,-1.12f,0,7.75f,1.43f,9.69f,1.27f);
        tier(shell,1,0,-2.22f,0,7.86f,1.16f,9.34f,1.29f);
        tier(shell,0,0,-3.27f,0,6.68f,1.13f,8.02f,1.07f);
        tier(shell,3,0,-3.88f,0,4.46f,.65f,5.94f,.87f);
        for(int i=-1;i<=1;i++) {
            tier(shell,4,0,-4.01f,i*1.75f,2.62f,.22f,1.64f,.39f);
            for(int side:new int[]{-1,1}) {
                block(shell,1,side*2.76f,-3.38f,i*2.10f,.70f,.20f,1.40f);
                block(shell,6,side*3.66f,-2.15f,i*2.33f,.51f,.41f,1.26f);
            }
        }
        block(shell,5,0,-1.13f,5.10f,1.40f,.9f,1.61f);
        var body=attach(root,"body",shell,0,-2.3f,0);
        var face=CubeListBuilder.create();
        tier(face,5,0,-2.20f,-.7f,4.06f,2.55f,3.74f,.52f);
        tier(face,6,0,.32f,-.85f,3.64f,.65f,3.44f,.41f);
        block(face,3,0,-2.34f,-1.25f,1.77f,.25f,1.49f);
        var head=attach(body,"head",face,0,-.13f,-4.9f);
        eyes(head,1.13f,-1.11f,-2.58f,.78f,7,8,9);
        for(int i=0;i<4;i++){
            int side=i%2*2-1;
            var fin=CubeListBuilder.create();
            tier(fin,5,side*1.00f,-.36f,0,2.74f,.99f,2.21f,.36f);
            tier(fin,3,side*2.14f,.28f,.21f,1.35f,.80f,1.87f,.32f);
            block(fin,6,side*2.72f,.53f,-.28f,.47f,.44f,.36f);
            attach(body,LEGS[i],fin,side*2.91f,1.00f,i<2?-2.64f:2.63f);
        }
    }

    private static void dragon(PartDefinition root) {
        var scales=CubeListBuilder.create();
        tier(scales,0,0,-2.42f,0,5.03f,3.99f,6.97f,.61f);
        tier(scales,2,0,.67f,-.29f,4.18f,1.41f,6.68f,.6f);
        for(int i=0;i<3;i++) block(scales,3,0,-3.19f,i*1.53f-.35f,.55f,.86f,1.03f);
        var body=attach(root,"body",scales,0,-5.15f,0);
        var face=CubeListBuilder.create();
        tier(face,0,0,-3.12f,-.67f,5.11f,3.79f,4.73f,.66f);
        tier(face,1,0,-1.32f,-3.21f,3.77f,1.53f,2.64f,.41f);
        for(int side:new int[]{-1,1})
            block(face,7,side*1.03f,-1.38f,-3.93f,.46f,.17f,.48f);
        var head=attach(body,"head",face,0,-2.35f,-2.45f);
        for(int side:new int[]{-1,1}){
            var horn=CubeListBuilder.create();
            block(horn,4,0,-1.38f,0,1.09f,1.68f,1.02f);
            block(horn,5,0,-2.24f,.21f,.72f,1.02f,.77f);
            block(horn,5,0,-2.88f,.43f,.43f,.81f,.48f);
            head.addOrReplaceChild("horn"+side,horn,pose(side*1.71f,-2.83f,.29f,-23,0,side*12));
        }
        eyes(head,1.63f,-1.85f,-3.06f,1.11f,6,7,5);
        var jaw=CubeListBuilder.create();
        tier(jaw,2,0,.04f,-1.02f,3.42f,.64f,2.92f,.44f);
        attach(head,"jaw",jaw,0,.19f,-1.94f);
        for(int i=0;i<4;i++){
            var foot=CubeListBuilder.create();
            block(foot,1,0,0,0,1.34f,2.41f,1.55f);
            block(foot,0,0,2.22f,-.25f,1.55f,.85f,2.06f);
            block(foot,5,0,2.65f,-1.21f,.62f,.31f,.43f);
            attach(body,LEGS[i],foot,(i%2*2-1)*1.62f,1.92f,i<2?-2.27f:2.26f);
        }
        for(int i=0;i<2;i++){
            int side=2*i-1;
            var wing=CubeListBuilder.create();
            for(int j=0;j<5;j++){
                float x=side*(.66f+j*1.0f),y=-.46f-j*.62f;
                float h=j==4?1.27f:3.26f+((j%2)==0?.83f:0);
                block(wing,3,x,y,0,1.11f,h,.49f);
                block(wing,1,x,y-.25f,0,1.14f,.63f,.65f);
            }
            attach(body,WINGS[i],wing,side*1.99f,-1.88f,1.86f);
        }
        var stem=CubeListBuilder.create();
        tier(stem,0,0,-.87f,1.82f,1.88f,1.88f,4.28f,.34f);
        var tail=attach(body,"tail",stem,0,-.02f,3.11f);
        var tip=CubeListBuilder.create();
        block(tip,1,0,-.60f,1.04f,1.22f,1.26f,2.51f);
        tier(tip,3,0,-1.09f,2.79f,1.65f,1.75f,1.75f,.41f);
        attach(tail,"tip",tip,0,0,3.80f);
    }
}
