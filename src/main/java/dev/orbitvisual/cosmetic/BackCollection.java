package dev.orbitvisual.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.orbitvisual.module.Cosmetics.Piece;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.ModelPart.Polygon;
import net.minecraft.client.model.geom.ModelPart.Vertex;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

import java.util.Set;

import static dev.orbitvisual.cosmetic.CosmeticModels.*;

final class BackCollection {
    private static final int[] SIDES = {-1, 1};
    private static final int PANELS = 4;
    private static final Set<Direction> SHEET = Set.of(Direction.NORTH, Direction.SOUTH);

    private BackCollection() {}

    static ModelPart create(Piece piece) {
        return switch (piece) {
            case MONARCH_WINGS, LUNA_MOTH -> butterfly(piece == Piece.LUNA_MOTH);
            case CLOCKWORK_WINGS -> clockwork();
            case CRYSTAL_FAN -> crystals();
            case ASTRAL_CAPE -> cape();
            case EXPLORER_PACK -> backpack();
            default -> throw new IllegalArgumentException("Unknown back model: " + piece);
        };
    }

    static void animate(Piece piece, ModelPart root, float time, float walk, float flying) {
        switch (piece) {
            case MONARCH_WINGS, LUNA_MOTH -> {
                boolean moth = piece == Piece.LUNA_MOTH;
                float phase = time * (moth ? .115f : .155f);
                for (int side : SIDES) {
                    var hinge = root.getChild(sideName(side));
                    hinge.yRot = -side * (.24f + (.19f + walk * .10f + flying * .48f) * sin(phase));
                    hinge.zRot = side * (.025f + .065f * sin(phase - .52f));
                    var lower = hinge.getChild("lower");
                    lower.yRot = -side * .14f * sin(phase - .84f);
                    lower.zRot = side * .06f * sin(phase - 1.15f);
                }
            }
            case CLOCKWORK_WINGS -> {
                float phase = time * .13f;
                for (int side : SIDES) {
                    var wing = root.getChild(sideName(side));
                    wing.yRot = -side * (.19f + (.075f + .24f * flying) * sin(phase));
                    wing.zRot = side * (.065f + (.052f + walk * .05f) * sin(phase - .45f));
                    var joint = wing.getChild("hinge");
                    joint.zRot = -side * (.10f + (.09f + .19f * flying) * sin(phase - .7f));
                    joint.getChild("gear").zRot = side * time * .055f;
                    wing.getChild("pinion").zRot = -side * time * .086f;
                }
            }
            case CRYSTAL_FAN -> {
                for (int i = 0; i < CRYSTAL_ANGLES.length; i++) {
                    var shard = root.getChild("shard" + i);
                    shard.zRot = rad(CRYSTAL_ANGLES[i]) + (.043f + .08f * flying) * sin(time * .10f + i * .91f);
                    shard.yRot = time * (.028f + .004f * i);
                    shard.y = 4.9f - .7f * sin(time * .085f + i * .93f);
                }
            }
            case ASTRAL_CAPE -> {
                var fabric = root.getChild("mantle");
                float breeze = .12f + walk * .41f + flying * .85f;
                for (int i = 0; i < 4; i++) {
                    fabric.xRot = (i == 0 ? .12f + breeze * .47f : .035f + breeze * .13f)
                            + (.042f + .055f * walk) * sin(time * .13f - i * .91f);
                    fabric.zRot = (.013f + .025f * walk) * sin(time * .092f - i * .58f);
                    if (i < 3) fabric = fabric.getChild("fold");
                }
            }
            case EXPLORER_PACK -> {
                var bag = root.getChild("bag");
                bag.y = .16f * walk * sin(time * .52f);
                bag.xRot = .023f * sin(time * .09f) + .048f * walk * sin(time * .42f);
                var lamp = bag.getChild("lantern");
                lamp.zRot = .12f * sin(time * .12f) + .25f * walk * sin(time * .40f - .4f);
                lamp.xRot = .075f * sin(time * .14f + .8f) + flying * .45f;
                bag.getChild("compass").getChild("needle").zRot = .11f * sin(time * .14f) - .30f;
            }
            default -> throw new IllegalArgumentException("Unknown back animation: " + piece);
        }
    }

    private static String sideName(int side) { return side < 0 ? "left" : "right"; }
    private static float rad(float a) { return (float)Math.toRadians(a); }
    private static float sin(float a) { return (float)Math.sin(a); }

    private static ModelPart butterfly(boolean moth) {
        var root = new MeshDefinition().getRoot();
        var clasp = CubeListBuilder.create();
        tier(clasp, 8, 0, -.7f, .8f, 3.8f, 5.2f, 2.2f, .55f);
        box(clasp, 9, -.6f, .25f, 1.94f, 1.2f, 3, .46f);
        root.addOrReplaceChild("clasp", clasp, PartPose.ZERO);
        for (int side : SIDES) {
            var wing = joint(root, sideName(side), PartPose.offset(side * 1.1f, 1, .9f));
            for (String name : new String[]{"upper", "lower"}) {
                var cells = CubeListBuilder.create();
                for (int i = 0; i < PANELS; i++) cells.addBox(0,0,0,1,1,.1f,SHEET);
                wing.addOrReplaceChild(name, cells, PartPose.ZERO);
            }
        }
        var model = root.bake(256,256);
        for (int side : SIDES) {
            var wing = model.getChild(sideName(side));
            wingSheet(wing.getChild("upper"), side, false, moth);
            wingSheet(wing.getChild("lower"), side, true, moth);
        }
        return model;
    }

    // Both sides use the same painted cells. The four curved strips catch light at different angles.
    private static void wingSheet(ModelPart wing, int side, boolean lower, boolean moth) {
        float width = lower ? (moth ? 18 : 15) : (moth ? 22 : 19);
        float top = lower ? -.9f : (moth ? -11 : -14);
        float bottom = lower ? (moth ? 21 : 12.5f) : 1.6f;
        int tileX = lower ? 128 : 0;
        wing.visit(new PoseStack(), (pose, name, i, cube) -> {
            float a = i / (float)PANELS, b = (i + 1f) / PANELS;
            Vertex va = wingVertex(a,0,side,width,top,bottom,tileX,lower);
            Vertex vb = wingVertex(b,0,side,width,top,bottom,tileX,lower);
            Vertex vc = wingVertex(b,1,side,width,top,bottom,tileX,lower);
            Vertex vd = wingVertex(a,1,side,width,top,bottom,tileX,lower);
            var normal = new Vector3f(vb.x()-va.x(),0,vb.z()-va.z()).cross(0,bottom-top,0).normalize();
            cube.polygons[0] = new Polygon(new Vertex[]{va,vb,vc,vd},normal);
            cube.polygons[1] = new Polygon(new Vertex[]{vd,vc,vb,va},new Vector3f(normal).negate());
        });
    }

    private static Vertex wingVertex(float u, float v, int side, float width, float top, float bottom, int tileX, boolean lower) {
        float bow = (lower ? .38f : 0) + u * 2.6f + sin(u * (float)Math.PI) * 1.15f;
        return new Vertex(side * u * width, top + (bottom-top)*v, bow,
                (tileX+.5f+127*u)/256f, (.5f+127*v)/256f);
    }

    private static ModelPart clockwork() {
        var root = new MeshDefinition().getRoot();
        var plate = CubeListBuilder.create();
        tier(plate, 0, 0, -.8f, .8f, 6, 6, 2.5f, .6f);
        box(plate, 2, -2.35f, -.3f, 2.08f, 4.7f, .65f, .34f);
        root.addOrReplaceChild("plate", plate, PartPose.ZERO);
        for (int side : SIDES) {
            var arm = joint(root, sideName(side), PartPose.offset(side*2.35f, 1.6f, 1.4f));
            beam(arm,"spar",side,0,0,8,-4.5f,1.35f,1.25f,1);
            beam(arm,"brace",side,.1f,2.1f,7.8f,-2.8f,.59f,1.20f,3);
            var wrist = joint(arm,"hinge", PartPose.offset(side*8,-4.5f,0));
            beam(wrist,"top_rail",side,0,0,11,-4.5f,.85f,.95f,2);
            for (int i=0;i<5;i++) {
                float len=10.4f-i*.89f, wide=2.2f-i*.15f;
                var blade=CubeListBuilder.create();
                box(blade,0,-wide*.54f,0,0,wide,len*.79f,.58f);
                box(blade,4,-wide*.39f,.9f,.62f,wide*.74f,len*.58f,.26f);
                box(blade,1,-wide*.35f,len*.78f,.04f,wide*.67f,len*.15f,.46f);
                box(blade,2,-wide*.16f,len*.93f,.10f,wide*.30f,len*.12f,.33f);
                wrist.addOrReplaceChild("vane"+i,blade,pose(side*(.7f+i*2.12f),-.45f-i*.90f,.14f,3,0,-side*(19+i*7)));
            }
            gear(wrist,"gear",0,0,1.05f,2.05f,8);
            gear(arm,"pinion",side*1.1f,.12f,1.0f,1.38f,6);
        }
        return root.bake(256,256);
    }

    private static void beam(PartDefinition parent,String name,int side,float x,float y,float endX,float endY,float width,float depth,int tile) {
        float dx=(endX-x)*side, dy=endY-y, length=(float)Math.hypot(dx,dy);
        var b=box(CubeListBuilder.create(),tile,-width/2,0,-depth/2,width,length,depth);
        parent.addOrReplaceChild(name,b,PartPose.offsetAndRotation(side*x,y,0,0,0,(float)Math.atan2(-dx,dy)));
    }

    private static void gear(PartDefinition parent,String name,float x,float y,float z,float r,int teeth) {
        var body=CubeListBuilder.create();
        box(body,2,-.68f*r,-.68f*r,0,1.36f*r,1.36f*r,.63f);
        box(body,0,-.41f*r,-.41f*r,.65f,.82f*r,.82f*r,.18f);
        box(body,3,-.17f*r,-.17f*r,.85f,.34f*r,.34f*r,.28f);
        var hub=parent.addOrReplaceChild(name,body,PartPose.offset(x,y,z));
        for (int i=0;i<teeth;i++) {
            var tooth=box(CubeListBuilder.create(),1,-.20f*r,-r,0,.4f*r,.55f*r,.60f);
            hub.addOrReplaceChild("tooth"+i,tooth,pose(0,0,0,0,0,i*360f/teeth));
        }
    }

    private static final float[] CRYSTAL_ANGLES = {-65,-42,-20,0,20,42,65};

    private static ModelPart crystals() {
        var root = new MeshDefinition().getRoot();
        var collar=CubeListBuilder.create();
        tier(collar,0,0,3.8f,1.3f,5.2f,2.1f,3.7f,.7f);
        tier(collar,1,0,3.55f,1.3f,5.4f,.55f,3.8f,.7f);
        root.addOrReplaceChild("setting",collar,PartPose.ZERO);
        for(int i=0;i<CRYSTAL_ANGLES.length;i++) {
            var facets=CubeListBuilder.create();
            for(int j=0;j<18;j++) facets.addBox(0,0,0,1,1,1,SHEET);
            root.addOrReplaceChild("shard"+i,facets,pose((i-3)*.65f,4.9f,2.05f+Math.abs(i-3)*.22f,0,0,CRYSTAL_ANGLES[i]));
        }
        var model=root.bake(256,256);
        for(int i=0;i<CRYSTAL_ANGLES.length;i++) {
            float length=17.7f-Math.abs(i-3)*1.8f, radius=1.6f-Math.abs(i-3)*.09f;
            model.getChild("shard"+i).visit(new PoseStack(),(pose,name,index,cube)->{
                int side=index%6, band=index/6;
                var a=facetPoint(side,band,radius,length);
                var b=facetPoint(side+1,band,radius,length);
                var c=facetPoint(side+1,band+1,radius,length);
                var d=facetPoint(side,band+1,radius,length);
                var normal=b.sub(a,new Vector3f()).cross(d.sub(a,new Vector3f())).normalize();
                int tile=(band==2?5:2)+side%3;
                Vertex[] face={facetVertex(a,tile,0,0),facetVertex(b,tile,1,0),facetVertex(c,tile,1,1),facetVertex(d,tile,0,1)};
                cube.polygons[0]=new Polygon(face,normal);
                cube.polygons[1]=new Polygon(new Vertex[]{face[3],face[2],face[1],face[0]},new Vector3f(normal).negate());
            });
        }
        return model;
    }

    private static Vector3f facetPoint(int side,int ring,float radius,float length) {
        float r=radius*switch(ring){case 0 -> .22f; case 1 -> .9f; case 2 -> 1f; default -> .026f;};
        float h=length*switch(ring){case 0 -> 0; case 1 -> -.18f; case 2 -> -.76f; default -> -1f;};
        double a=side*Math.PI/3;
        return new Vector3f((float)Math.cos(a)*r,h,(float)Math.sin(a)*r);
    }

    private static Vertex facetVertex(Vector3f p,int tile,int u,int v) {
        return new Vertex(p.x,p.y,p.z,((tile%4)*64+2+u*56)/256f,((tile/4)*64+2+v*56)/256f);
    }

    private static ModelPart cape() {
        var root=new MeshDefinition().getRoot();
        var at=root;
        for (int i=0;i<4;i++) {
            float width=8.3f+i*.96f;
            var cloth=CubeListBuilder.create();
            box(cloth,0,-width/2,0,.30f,width,4.65f,.60f);
            box(cloth,1,-width/2,0,.94f,.49f,4.57f,.14f);
            box(cloth,1,width/2-.49f,0,.94f,.49f,4.57f,.14f);
            if (i==3) {
                for(int j=0;j<5;j++) box(cloth,j%2==0?1:2,-width/2+j*width/5,4.22f,.33f,width/5-.08f,j%2==0?1.27f:.8f,.6f);
            }
            at=at.addOrReplaceChild(i==0?"mantle":"fold",cloth,PartPose.offset(0,i==0?-1.35f:4.48f,i==0?.45f:.08f));
            for(int j=0;j<3;j++) {
                float sx=sin(i*2.25f+j*3f)*width*.30f, sy=.64f+j*1.47f;
                var star=CubeListBuilder.create();
                box(star,j==1?3:2,-.11f,-.41f,0,.22f,.82f,.16f);
                box(star,j==1?3:2,-.35f,-.11f,.01f,.70f,.22f,.17f);
                at.addOrReplaceChild("star"+j,star,pose(sx,sy,1.02f,0,0,j==1?18:0));
            }
        }
        var brooch=CubeListBuilder.create();
        box(brooch,2,-3.85f,-1.7f,.62f,7.7f,.70f,1.30f);
        box(brooch,3,-.76f,-1.84f,1.6f,1.52f,1.45f,.68f);
        root.addOrReplaceChild("brooch",brooch,PartPose.ZERO);
        return root.bake(256,256);
    }

    private static ModelPart backpack() {
        var root=new MeshDefinition().getRoot();
        var canvas=CubeListBuilder.create();
        tier(canvas,0,0,-.25f,2.3f,8.35f,8.8f,4.45f,.72f);
        tier(canvas,1,0,-.78f,2.4f,8.6f,2.95f,4.66f,.62f);
        tier(canvas,2,0,7.98f,2.3f,8.45f,1.02f,4.52f,.65f);
        box(canvas,0,-2.85f,4.38f,4.18f,5.7f,3.14f,1.38f);
        box(canvas,1,-3.07f,4.08f,4.50f,6.14f,.92f,1.29f);
        for(int side:SIDES) {
            box(canvas,2,side*2.72f-.43f,-.57f,4.61f,.86f,4.52f,.34f);
            box(canvas,3,side*2.72f-.58f,2.09f,4.92f,1.16f,.74f,.22f);
            box(canvas,2,side*2.72f-.26f,2.25f,5.06f,.52f,.39f,.13f);
        }
        // A rolled blanket strapped across the lid, with an exposed coil at each end.
        box(canvas,4,-5.3f,-3.3f,.93f,10.6f,2.50f,2.9f);
        box(canvas,5,-5.3f,-3.73f,1.51f,10.6f,.46f,1.68f);
        for(int side:SIDES) {
            box(canvas,2,side*2.8f-.42f,-3.83f,.83f,.84f,3.19f,3.06f);
            box(canvas,5,side*5.36f-.07f,-2.83f,1.50f,.14f,1.57f,1.73f);
            box(canvas,4,side*5.47f-.08f,-2.49f,1.78f,.16f,.88f,1.10f);
        }
        var bag=root.addOrReplaceChild("bag",canvas,PartPose.ZERO);
        var lamp=CubeListBuilder.create();
        box(lamp,3,-.12f,0,-.12f,.24f,1.60f,.24f);
        tier(lamp,2,0,1.52f,0,1.82f,.52f,1.78f,.30f);
        box(lamp,6,-.65f,2.04f,-.63f,1.30f,1.84f,1.26f);
        tier(lamp,3,0,3.88f,0,1.75f,.39f,1.70f,.28f);
        for(int side:SIDES) box(lamp,3,side*.73f-.11f,2.0f,-.07f,.22f,1.94f,.18f);
        bag.addOrReplaceChild("lantern",lamp,PartPose.offset(4.86f,2.05f,3.2f));
        var dial=CubeListBuilder.create();
        box(dial,3,-1.05f,-1,0,2.10f,2.0f,.41f);
        box(dial,7,-.81f,-.78f,.43f,1.62f,1.56f,.18f);
        var compass=bag.addOrReplaceChild("compass",dial,pose(-2.22f,6.12f,5.66f,0,0,12));
        compass.addOrReplaceChild("needle",box(CubeListBuilder.create(),1,-.12f,-.58f,0,.24f,1.16f,.12f),PartPose.offset(0,0,.64f));
        return root.bake(256,256);
    }
}
