package dev.cartobag.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

/** Units are quarter skin pixels. Positive X is the wearer's left, positive Z is back. */
final class BagModel {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            dev.cartobag.CartographerBag.ID, "textures/entity/cartographer_bag.png");

    static ModelPart bake(boolean pencil,boolean nether,boolean end) {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        // These parts stay in bind pose. Use separate matrices for deferred renders of different players.
        strap(root,"front",60).addOrReplaceChild("slider", CubeListBuilder.create()
                .texOffs(80,36).addBox(-3.5f,14,-1.75f,7,6,1),PartPose.ZERO);
        strap(root,"back",56);
        strap(root,"return",16);
        strap(root,"shoulder",20);

        var leather = CubeListBuilder.create()
                .texOffs(0,0).addBox(-10,0,-4,20,28,8)
                .texOffs(0,36).addBox(-11,-1,-5,22,10,10)
                .texOffs(0,58).addBox(-2,7,4,4,6,2);
        for(int side:new int[]{-1,1})
            leather.texOffs(16,58).addBox(side*9-2,-3,-2,4,3,4);
        var pouch = root.addOrReplaceChild("satchel",leather,
                PartPose.ZERO);
        // Embroidery on the outer (+Z) leather, just below the clasp, beside the pencil.
        if(nether)pouch.addOrReplaceChild("nether_patch",CubeListBuilder.create()
                .texOffs(0,104).addBox(-9,15,3.35f,8,8,1),PartPose.ZERO);
        if(end)pouch.addOrReplaceChild("end_patch",CubeListBuilder.create()
                .texOffs(20,104).addBox(1,19.5f,3.35f,8,8,1),PartPose.ZERO);
        // Keep the pencil on the outside, clear of the hand and clasp.
        if(pencil)pouch.addOrReplaceChild("pencil",CubeListBuilder.create()
                .texOffs(0,80).addBox(-1.5f,-5,-1.5f,3,14,3)
                .texOffs(14,80).addBox(-1.6f,-7,-1.6f,3.2f,2,3.2f)
                .texOffs(28,80).addBox(-1.5f,-9,-1.5f,3,2,3)
                .texOffs(42,80).addBox(-1.5f,9,-1.5f,3,1,3)
                .texOffs(56,80).addBox(-1,10,-1,2,2,2)
                .texOffs(66,80).addBox(-0.5f,12,-0.5f,1,1.5f,1)
                .texOffs(72,80).addBox(-2.5f,-2,-2,5,3,4)
                .texOffs(92,80).addBox(-2.5f,5.5f,-2.75f,5,3,5),
                PartPose.offsetAndRotation(6,6.5f,6.35f,0,0,0));
        return LayerDefinition.create(mesh, 128, 128).bakeRoot();
    }

    // On the left of the flap, above the two dimension patches and clear of the clasp.
    static ModelPart meter(int tier){
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("odometer",CubeListBuilder.create()
                .texOffs(18*tier,118).addBox(-10,0,4.35f,8,8,1),PartPose.ZERO);
        return LayerDefinition.create(mesh,128,128).bakeRoot();
    }

    // Separate sheets share the pouch transform, including its seated position.
    static ModelPart flag(){
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("pennant",CubeListBuilder.create()
                .texOffs(60,0).addBox(-7,-17,4.1f,1,18,1)
                .texOffs(65,0).addBox(-7.5f,-18,3.6f,2,2,2)
                .texOffs(74,0).addBox(-6,-16,4.1f,10,7,1),PartPose.ZERO);
        return LayerDefinition.create(mesh,128,128).bakeRoot();
    }

    static ModelPart papers(int level){
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        for(int i=0;i<level;i++){
            int height=7+2*i;
            float angle=switch(i){case 0 -> -0.13f; case 1 -> 0.20f; default -> -0.035f;};
            float x=switch(i){case 0 -> -0.8f; case 1 -> 0.9f; default -> -0.3f;};
            root.addOrReplaceChild("paper_"+i,CubeListBuilder.create()
                    .texOffs(42+28*i,104).addBox(-6,-height,-0.5f,12,height,1),
                    PartPose.offsetAndRotation(x,1,3.4f-1.45f*i,0,0,angle));
        }
        return LayerDefinition.create(mesh,128,128).bakeRoot();
    }

    private static PartDefinition strap(PartDefinition root,String name,float length){
        return root.addOrReplaceChild(name,CubeListBuilder.create()
                .texOffs(104,0).addBox(-2.5f,-0.6f,-0.8f,5,length+1.2f,1.6f),PartPose.ZERO);
    }

    static void submit(PoseStack m,SubmitNodeCollector out,ModelPart part,int light,int outline){
        out.submitModelPart(part,m,RenderTypes.entityCutout(TEXTURE),
                light,OverlayTexture.NO_OVERLAY,null,-1,outline);
    }

    private static void segment(PoseStack m,SubmitNodeCollector out,ModelPart part,int light,int outline,
                                float length,float x,float y,float z,float tx,float ty,float tz){
        float dx=tx-x,dy=ty-y,dz=tz-z;
        double xy=Math.hypot(dx,dy);
        m.pushPose();
        m.translate(x/16,y/16,z/16);
        m.rotate(Axis.ZP.rotation((float)Math.atan2(-dx,dy)));
        m.rotate(Axis.XP.rotation((float)Math.atan2(dz,xy)));
        m.scale(1,(float)Math.hypot(xy,dz)/length,1);
        submit(m,out,part,light,outline);
        m.popPose();
    }

    static void straps(PoseStack m,SubmitNodeCollector out,ModelPart bag,int light,int outline,
                       BagMotion.Pose pose,float seat,boolean armored){
        // Transform both leather loops exactly like the pouch, keeping the shoulder anchor fixed.
        var front=pose.rotation().transform(new Vector3f(-9,-1,0)).add(pose.x(),pose.y(),pose.z());
        var back=pose.rotation().transform(new Vector3f(9,-1,0)).add(pose.x(),pose.y(),pose.z());
        float bendX=back.x+7,bendY=41-20*seat;
        float depth=armored?13.5f:10,top=armored?-5.2f:-1;
        segment(m,out,bag.getChild("shoulder"),light,outline,20,14,top,-depth,14,top,depth);
        if(armored){
            // Guide the strap around the outside of the chestplate before turning toward the loop.
            float elbow=Math.min(front.y-3,45);
            segment(m,out,bag.getChild("front"),light,outline,60,14,top,-depth,-20,elbow,-depth);
            segment(m,out,bag.getChild("return"),light,outline,16,-20,elbow,-depth,front.x,front.y,front.z);
        }else segment(m,out,bag.getChild("front"),light,outline,60,14,top,-depth,front.x,front.y,front.z);
        segment(m,out,bag.getChild("back"),light,outline,56,14,top,depth,bendX,bendY,depth);
        segment(m,out,bag.getChild("return"),light,outline,16,bendX,bendY,depth,back.x,back.y,back.z);
    }
}
