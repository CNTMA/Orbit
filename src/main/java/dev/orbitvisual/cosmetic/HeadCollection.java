package dev.orbitvisual.cosmetic;

import dev.orbitvisual.module.Cosmetics.Piece;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

import static dev.orbitvisual.cosmetic.CosmeticModels.box;
import static dev.orbitvisual.cosmetic.CosmeticModels.joint;
import static dev.orbitvisual.cosmetic.CosmeticModels.pose;
import static dev.orbitvisual.cosmetic.CosmeticModels.tier;

final class HeadCollection {
    private HeadCollection() {}

    static ModelPart create(Piece piece) {
        var root = new MeshDefinition().getRoot();
        switch (piece) {
            case AURORA_CROWN -> crown(root);
            case AVIATOR_GOGGLES -> goggles(root);
            case KITSUNE_MASK -> kitsune(root);
            case AXOLOTL_HOOD -> axolotl(root);
            case ORBIT_HALO -> halo(root);
            case PIRATE_TRICORN -> tricorn(root);
            default -> throw new IllegalArgumentException("Unknown headpiece " + piece);
        }
        return root.bake(256, 256);
    }

    private static void band(PartDefinition parent, int material, float y, float height, float halfWidth) {
        var band = CubeListBuilder.create();
        float inner = halfWidth - .45f;
        box(band, material, -halfWidth, y, -halfWidth, halfWidth*2, height, .45f);
        box(band, material, -halfWidth, y, inner, halfWidth*2, height, .45f);
        box(band, material, -halfWidth, y, -inner, .45f, height, inner*2);
        box(band, material, inner, y, -inner, .45f, height, inner*2);
        parent.addOrReplaceChild("band", band, PartPose.ZERO);
    }

    // The diadem has a pointed crest on the forehead and shorter crystals at each temple.
    private static void crown(PartDefinition root) {
        band(root, 0, -.45f, 1.25f, 4.53f);
        var rail = CubeListBuilder.create();
        box(rail, 1, -4.58f, -.55f, -4.64f, 9.16f, .34f, .42f);
        box(rail, 1, -4.58f, .62f, -4.64f, 9.16f, .26f, .42f);
        root.addOrReplaceChild("filigree", rail, PartPose.ZERO);
        for (int i = -2; i <= 2; i++) {
            float height = 4.9f - Math.abs(i)*1.02f;
            var shard = CubeListBuilder.create();
            box(shard, 0, -.68f, -.48f, -.43f, 1.36f, .78f, .86f);
            box(shard, 3, -.55f, -height*.62f, -.38f, 1.10f, height*.62f, .76f);
            box(shard, 2, -.37f, -height*.85f, -.33f, .74f, height*.26f, .66f);
            box(shard, 4, -.16f, -height, -.20f, .32f, height*.16f, .40f);
            box(shard, 4, -.40f, -height*.58f, -.39f, .22f, height*.39f, .07f);
            root.addOrReplaceChild("crest" + (i+2), shard, pose(i*1.72f, -.46f, -4.34f, 0, 0, i*10));
        }
        for (int side : new int[]{-1, 1}) {
            var chain = CubeListBuilder.create();
            box(chain, 1, -.12f, -.10f, -.13f, .24f, 1.57f, .26f);
            box(chain, 3, -.42f, 1.35f, -.35f, .84f, .79f, .70f);
            box(chain, 2, -.21f, 2.12f, -.21f, .42f, .45f, .42f);
            root.addOrReplaceChild("pendant" + side, chain, PartPose.offset(side*4.68f,.39f,-1.7f));
        }
    }

    private static void goggles(PartDefinition root) {
        band(root, 0, -.45f, 1.42f, 4.58f);
        var bridge = CubeListBuilder.create();
        box(bridge, 1, -1.02f, -.56f, -5.05f, 2.04f, .64f, .69f);
        box(bridge, 1, -4.93f, -.65f, .58f, .54f, 2.03f, 1.84f);
        box(bridge, 0, -5.02f, -.31f, .88f, .19f, 1.31f, 1.24f);
        root.addOrReplaceChild("buckle", bridge, PartPose.ZERO);
        for (int side : new int[]{-1,1}) {
            var lens = CubeListBuilder.create();
            box(lens, 2, -1.68f, -.87f, -.45f, 3.36f, 1.74f, 1.08f);
            box(lens, 1, -1.19f, -1.35f, -.45f, 2.38f, 2.70f, 1.08f);
            box(lens, 3, -1.32f, -.71f, -.58f, 2.64f, 1.42f, .18f);
            box(lens, 3, -.94f, -.99f, -.60f, 1.88f, 1.98f, .18f);
            box(lens, 4, -.85f, -.72f, -.68f, .35f, 1.1f, .10f);
            box(lens, 4, -.47f, -.88f, -.68f, .47f, .25f, .10f);
            var socket = root.addOrReplaceChild("lens"+side, lens, pose(side*2.15f,-.05f,-4.73f, -9, -side*4, side*4));
            if (side == -1) {
                var loupe = CubeListBuilder.create();
                box(loupe, 2, -.17f, -1.38f, -.14f, .34f, 1.53f, .28f);
                box(loupe, 1, -.78f, -2.52f, -.24f, 1.56f, 1.42f, .48f);
                box(loupe, 5, -.60f, -2.34f, -.28f, 1.20f, 1.06f, .16f);
                box(loupe, 4, -.42f, -2.16f, -.33f, .32f, .40f, .09f);
                socket.addOrReplaceChild("loupe", loupe, PartPose.offset(-1.3f,-.15f,-.70f));
            }
        }
    }

    private static void kitsune(PartDefinition root) {
        band(root, 3, .15f, .5f, 4.48f);
        var face = CubeListBuilder.create();
        box(face, 0, -2.40f,-1.54f,-.58f,4.80f,2.50f,1.05f);
        box(face, 0, -1.88f,.95f,-.51f,3.76f,1.01f,.92f);
        box(face, 0, -1.19f,1.94f,-.46f,2.38f,.76f,.81f);
        box(face, 0, -.62f,2.60f,-.39f,1.24f,.45f,.68f);
        box(face, 2, -.44f,1.06f,-.75f,.88f,.40f,.25f);
        var mask = root.addOrReplaceChild("mask", face, pose(-3.92f, .16f,-3.85f, -5,38,-17));
        for (int side : new int[]{-1,1}) {
            var ear = CubeListBuilder.create();
            box(ear, 0,-.79f,-1.29f,-.42f,1.58f,1.57f,.84f);
            box(ear, 0,-.53f,-2.14f,-.34f,1.06f,.89f,.68f);
            box(ear, 1,-.28f,-2.67f,-.27f,.56f,.55f,.54f);
            box(ear, 1,-.37f,-1.57f,-.48f,.74f,1.29f,.19f);
            mask.addOrReplaceChild("ear"+side, ear, pose(side*1.57f,-1.40f,0,0,0,side*16));
            var mark = CubeListBuilder.create();
            box(mark, 2, -.71f,-.14f,-.13f,1.42f,.31f,.26f);
            box(mark, 1, -.49f,.65f,-.06f,1.15f,.25f,.19f);
            box(mark, 1, -.31f,.99f,-.04f,.78f,.15f,.14f);
            mask.addOrReplaceChild("paint"+side,mark,pose(side*1.17f,-.22f,-.63f,0,0,-side*17));
        }
        var tassel = CubeListBuilder.create();
        box(tassel,3,-.13f,-.04f,-.13f,.26f,1.42f,.26f);
        box(tassel,4,-.40f,1.24f,-.37f,.80f,.73f,.74f);
        box(tassel,1,-.44f,1.91f,-.32f,.88f,1.62f,.64f);
        box(tassel,1,-.24f,3.48f,-.23f,.48f,.65f,.46f);
        mask.addOrReplaceChild("tassel",tassel,PartPose.offset(-2.2f,.65f,0));
    }

    private static void axolotl(PartDefinition root) {
        var cloth = CubeListBuilder.create();
        tier(cloth,0,0,-1.16f,0,9.55f,1.47f,9.60f,.53f);
        box(cloth,0,-4.74f,.25f,3.96f,9.48f,4.17f,.86f);
        for (int side : new int[]{-1,1}) {
            float x=side*4.46f;
            box(cloth,0,x-.36f,.25f,-3.96f,.72f,4.15f,8.05f);
            box(cloth,1,x-.39f,4.36f,-3.63f,.78f,.42f,7.63f);
            box(cloth,2,side*2.75f-.50f,-1.75f,-4.61f,1,.95f,.48f);
            box(cloth,4,side*2.75f-.35f,-1.62f,-4.89f,.31f,.32f,.13f);
            box(cloth,3,side*3.47f-.46f,-.51f,-4.84f,.92f,.33f,.20f);
        }
        box(cloth,2,-.55f,-.22f,-4.86f,1.10f,.17f,.21f);
        root.addOrReplaceChild("hood",cloth,PartPose.ZERO);
        for(int side : new int[]{-1,1}) {
            var gills=joint(root,"gills"+side,PartPose.offset(side*4.50f,.45f,-1.36f));
            for(int i=0;i<3;i++) {
                var stem=CubeListBuilder.create();
                box(stem,3,-.26f,-2.97f,-.33f,.52f,3.22f,.66f);
                box(stem,1,-.54f,-3.39f,-.27f,1.08f,1.30f,.54f);
                box(stem,3,-.71f,-3.13f,-.23f,1.42f,.47f,.46f);
                box(stem,4,-.20f,-3.52f,-.17f,.40f,.35f,.34f);
                gills.addOrReplaceChild("branch"+i,stem,pose(0,i*.46f,i*.43f,0,0,side*(36+i*40)));
            }
        }
    }

    private static void halo(PartDefinition root) {
        var orbit=joint(root,"orbit",PartPose.offset(0,-3.07f,0));
        var ring=joint(orbit,"ring",PartPose.ZERO);
        final int facets=16;
        for (int i=0;i<facets;i++) {
            double a=2*Math.PI*i/facets;
            var facet=CubeListBuilder.create();
            box(facet,0,-1.28f,-.19f,-.25f,2.56f,.38f,.50f);
            box(facet,1,-.87f,-.22f,-.28f,1.74f,.20f,.17f);
            ring.addOrReplaceChild("arc"+i,facet,pose(6.28f*(float)Math.sin(a),0,6.28f*(float)Math.cos(a),0,i*360f/facets,0));
        }
        var satellite=joint(orbit,"satellite",PartPose.ZERO);
        var moon=CubeListBuilder.create();
        tier(moon,2,6.25f,-.70f,0,1.62f,1.40f,1.58f,.26f);
        box(moon,4,5.91f,-.74f,-.82f,.47f,.40f,.23f);
        satellite.addOrReplaceChild("moon",moon,PartPose.ZERO);
        var spark=CubeListBuilder.create();
        box(spark,1,-6.54f,-.83f,-.19f,.43f,1.66f,.38f);
        box(spark,1,-7.10f,-.22f,-.19f,1.55f,.44f,.38f);
        satellite.addOrReplaceChild("spark",spark,PartPose.ZERO);
    }

    private static void tricorn(PartDefinition root) {
        var felt=CubeListBuilder.create();
        // A triangular brim narrows to a single forward point.
        for (int i=0;i<8;i++) {
            float width=2.74f+i*1.44f;
            float z=-7.19f+i*1.59f;
            box(felt,0,-width/2,-.39f,z,width,.68f,1.59f);
            for(int side:new int[]{-1,1}) {
                float x=side*(width/2-.49f);
                box(felt,0,x-.49f,-1.52f,z,.98f,1.17f,1.59f);
                box(felt,1,x-.53f,-1.68f,z-.03f,1.06f,.28f,1.65f);
            }
        }
        box(felt,0,-6.40f,-1.38f,4.72f,12.80f,1.05f,.82f);
        box(felt,1,-6.52f,-1.62f,4.68f,13.04f,.33f,.90f);
        tier(felt,0,0,-2.96f,.10f,9.13f,2.60f,9.18f,1.47f);
        tier(felt,3,0,-1.68f,.1f,9.27f,.90f,9.33f,1.53f);
        tier(felt,0,.1f,-3.91f,.20f,7.34f,1.01f,7.12f,1.10f);
        box(felt,1,-.70f,-1.86f,-4.64f,1.40f,1.20f,.22f);
        box(felt,3,-.39f,-1.63f,-4.78f,.78f,.72f,.22f);
        root.addOrReplaceChild("hat",felt,PartPose.ZERO);
        var plume=CubeListBuilder.create();
        box(plume,1,-.14f,-5.80f,-.14f,.28f,5.90f,.28f);
        for(int i=0;i<5;i++) {
            float w=i==4?.58f:1.75f-i*.17f;
            box(plume,i%2==0?2:4,-w*.68f,-2.25f-i*.92f,-.28f,w,.99f,.54f);
            box(plume,4,-w*.80f,-2.09f-i*.92f,-.29f,w*.33f,.49f,.56f);
        }
        root.addOrReplaceChild("plume",plume,pose(-4.30f,-1.58f,.20f,-17,0,-38));
    }

    static void animate(Piece piece, ModelPart root, float time, float walk) {
        float idle=(float)Math.sin(time*.095f);
        float gait=walk*(float)Math.sin(time*.39f);
        switch(piece) {
            case AURORA_CROWN -> {
                for(int i=0;i<5;i++) {
                    var crest=root.getChild("crest"+i);
                    crest.y=-.46f-.17f*(float)Math.sin(time*.12f+i*.91f);
                }
                for(int side:new int[]{-1,1}) {
                    var pendant=root.getChild("pendant"+side);
                    pendant.zRot=side*(.14f*idle+.15f*gait);
                    pendant.xRot=.15f*(float)Math.cos(time*.095f);
                }
            }
            case AVIATOR_GOGGLES -> {
                var loupe=root.getChild("lens-1").getChild("loupe");
                loupe.zRot=-.62f+.38f*idle+.21f*gait;
                loupe.xRot=-.16f+.15f*(float)Math.cos(time*.095f);
            }
            case KITSUNE_MASK -> {
                var tassel=root.getChild("mask").getChild("tassel");
                tassel.zRot=.30f+.23f*idle+.34f*gait;
                tassel.xRot=.16f*(float)Math.cos(time*.11f);
            }
            case AXOLOTL_HOOD -> {
                for(int side:new int[]{-1,1}) {
                    var gills=root.getChild("gills"+side);
                    gills.zRot=side*(.12f*idle+.10f*gait);
                    gills.yRot=side*.19f*(float)Math.cos(time*.09f);
                }
            }
            case ORBIT_HALO -> {
                var orbit=root.getChild("orbit");
                orbit.y=-3.07f-.40f*idle;
                orbit.xRot=.27f+.055f*(float)Math.cos(time*.075f);
                orbit.zRot=.10f*idle;
                orbit.getChild("satellite").yRot=time*.068f;
            }
            case PIRATE_TRICORN -> {
                var plume=root.getChild("plume");
                plume.zRot=-.66f+.11f*idle+.20f*gait;
                plume.xRot=-.30f+.12f*(float)Math.cos(time*.09f);
            }
            default -> throw new IllegalArgumentException("Unknown headpiece " + piece);
        }
    }
}
