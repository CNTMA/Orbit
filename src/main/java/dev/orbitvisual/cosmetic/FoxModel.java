package dev.orbitvisual.cosmetic;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;

import static dev.orbitvisual.cosmetic.CosmeticModels.*;

final class FoxModel {
    private static final String[] LEGS = {"front_l", "front_r", "hind_l", "hind_r"};

    static ModelPart create() {
        var root = new MeshDefinition().getRoot();
        var torso = CubeListBuilder.create();
        tier(torso,0,0,-2.16f,0,5.08f,3.98f,9.15f,.67f);
        tier(torso,1,0,-2.49f,.65f,3.92f,.40f,7.36f,.42f);
        tier(torso,3,0,1.52f,-.21f,3.97f,.61f,7.93f,.42f);
        box(torso,3,-1.69f,-1.4f,-4.66f,3.38f,2.4f,.63f);
        box(torso,4,-1.04f,.93f,-4.59f,2.08f,.96f,.53f);
        root.addOrReplaceChild("body",torso,PartPose.offset(0,-5.17f,0));
        var face = CubeListBuilder.create();
        tier(face,0,0,-3.05f,-1.40f,6.53f,4.19f,4.97f,.57f);
        tier(face,2,0,-.17f,-1.67f,6.66f,1.23f,4.49f,.57f);
        box(face,3,-1.85f,-.26f,-4.58f,3.70f,1.24f,1.35f);
        box(face,4,-1.28f,-.09f,-5.27f,2.56f,.92f,.84f);
        box(face,5,-.72f,-.42f,-5.54f,1.44f,.67f,.59f);
        for(int side:new int[]{-1,1}) {
            box(face,4,side*2.15f-.79f,-.27f,-3.82f,1.58f,1.06f,.65f);
            box(face,3,side*3.13f-.40f,-.62f,-2.59f,.80f,.99f,1.74f);
            box(face,1,side*1.98f-.46f,-2.08f,-3.94f,.92f,.38f,.26f);
        }
        var head=root.addOrReplaceChild("head",face,PartPose.offset(0,-7.12f,-3.40f));
        for(int side:new int[]{-1,1}) {
            var ear=CubeListBuilder.create();
            box(ear,0,-1.26f,-1.32f,-.84f,2.52f,1.66f,1.66f);
            box(ear,1,-1.06f,-2.51f,-.72f,2.12f,1.29f,1.54f);
            box(ear,5,-.75f,-3.38f,-.53f,1.50f,.98f,1.26f);
            box(ear,5,-.37f,-3.99f,-.34f,.74f,.75f,.91f);
            box(ear,6,-.65f,-1.71f,-.88f,1.30f,1.65f,.26f);
            box(ear,7,-.32f,-2.39f,-.78f,.64f,.83f,.20f);
            head.addOrReplaceChild(side<0?"ear_l":"ear_r",ear,pose(side*2.08f,-2.76f,-1.47f,-4,0,side*12));
            var eye=CubeListBuilder.create();
            box(eye,5,-.61f,-.52f,-.11f,1.22f,1.04f,.23f);
            box(eye,8,-.25f,-.22f,-.19f,.56f,.60f,.10f);
            box(eye,4,-.23f,-.37f,-.25f,.31f,.29f,.08f);
            head.addOrReplaceChild(side<0?"eye_l":"eye_r",eye,PartPose.offset(side*1.82f,-1.08f,-3.92f));
        }
        for(int i=0;i<LEGS.length;i++) {
            var paw=CubeListBuilder.create();
            box(paw,1,-.77f,0,-.87f,1.54f,2.16f,1.79f);
            box(paw,5,-.68f,1.98f,-.78f,1.36f,1.87f,1.61f);
            box(paw,5,-.74f,3.51f,-1.08f,1.48f,.65f,1.93f);
            root.addOrReplaceChild(LEGS[i],paw,PartPose.offset((i%2==0?-1:1)*1.69f,-4.16f,i<2?-2.91f:2.86f));
        }
        var brush=CubeListBuilder.create();
        tier(brush,1,0,-1.27f,1.71f,2.79f,2.53f,4.15f,.32f);
        tier(brush,0,0,-1.83f,3.82f,3.48f,3.47f,3.05f,.43f);
        var tail=root.addOrReplaceChild("tail",brush,pose(0,-5.50f,3.79f,-16,11,0));
        var plume=CubeListBuilder.create();
        tier(plume,0,0,-2.17f,.83f,4.13f,4.07f,4.04f,.61f);
        tier(plume,2,0,-1.89f,2.95f,3.64f,3.56f,2.44f,.48f);
        tier(plume,4,0,-1.53f,4.43f,2.98f,2.91f,2.27f,.43f);
        tier(plume,4,0,-.94f,5.91f,1.95f,1.81f,1.58f,.26f);
        box(plume,4,-.45f,-.43f,6.56f,.9f,.83f,.80f);
        tail.addOrReplaceChild("brush",plume,PartPose.offset(0,-.03f,4.50f));
        return root.bake(256,256);
    }

    static void animate(ModelPart root,float time,float walk,float sitting) {
        float cadence=time*.63f, stride=walk*(1-sitting), beat=(float)Math.sin(cadence);
        float breath=(float)Math.sin(time*.098f), sniff=Math.max(0,(float)Math.sin(time*.145f)-.48f);
        var body=root.getChild("body");
        body.y=-5.17f+1.29f*sitting-.54f*stride*Math.abs(beat)+.07f*breath;
        body.xRot=-.15f*sitting+.054f*stride*(float)Math.sin(cadence*2);
        var head=root.getChild("head");
        head.y=-7.12f+.47f*sitting+.14f*breath-.39f*stride*Math.abs(beat);
        head.xRot=.065f+sniff*.39f+stride*.07f*beat;
        head.yRot=.27f*(float)Math.sin(time*.066f);
        head.zRot=.10f*(float)Math.sin(time*.048f+.8f);
        float blink=Math.max(.08f,Math.min(1,Math.abs((time%91)-7)/1.9f));
        head.getChild("eye_l").yScale=blink;head.getChild("eye_r").yScale=blink;
        head.getChild("ear_l").zRot=-.21f-Math.max(0,(float)Math.sin(time*.20f)-.77f)*1.35f;
        head.getChild("ear_r").yRot=.06f+Math.max(0,(float)Math.sin(time*.19f+.97f)-.64f)*.9f;
        for(int i=0;i<LEGS.length;i++){
            float pawStep=(i==0||i==3?1:-1)*beat;
            var leg=root.getChild(LEGS[i]);
            leg.xRot=pawStep*stride*.83f-(i<2?.13f:.97f)*sitting;
            leg.y=-4.16f+(i<2?.16f:1.75f)*sitting-Math.max(0,pawStep)*.36f*stride;
        }
        var tail=root.getChild("tail");var brush=tail.getChild("brush");
        tail.y=-5.50f+.81f*sitting;tail.xRot=.22f-.57f*stride+.06f*breath;
        tail.yRot=.17f+1.04f*sitting+(.30f+.35f*walk)*(float)Math.sin(time*.13f);
        brush.yRot=.16f+.64f*sitting+.28f*(float)Math.sin(time*.13f-.95f);
        brush.xRot=-.11f-.25f*sitting+.15f*(float)Math.cos(time*.13f-.67f);
    }
}
