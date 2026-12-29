package dev.cartobag.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

final class ReadingModel {
    private static final Identifier ATLAS=Identifier.fromNamespaceAndPath("cartobag","textures/entity/folio.png");
    private static final Identifier NETHER=Identifier.fromNamespaceAndPath("cartobag","textures/entity/folio_nether.png");
    private static final Identifier END=Identifier.fromNamespaceAndPath("cartobag","textures/entity/folio_end.png");
    private final ModelPart[][] legs=new ModelPart[2][4];
    private final ModelPart folio;
    ReadingModel(){
        for(int side=0;side<2;side++)for(int i=0;i<4;i++){
            boolean layer=i>=2;
            int u=side==0?0:layer?0:16, v=side==0?(layer?32:16):48;
            var mesh=new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("part",CubeListBuilder.create()
                    .texOffs(u,v+6*(i%2)).addBox(-2,0,-2,4,6,4,new CubeDeformation(layer?0.243f:0)),
                    PartPose.ZERO);
            legs[side][i]=LayerDefinition.create(mesh,64,64).bakeRoot();
        }
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("sheet",CubeListBuilder.create()
                .texOffs(0,0).addBox(-24,-16,-0.5f,48,32,1)
                .texOffs(0,34).addBox(-25,-17,-1.5f,3,34,3)
                .texOffs(12,34).addBox(22,-17,-1.5f,3,34,3),PartPose.ZERO);
        folio=LayerDefinition.create(mesh,128,80).bakeRoot();
    }
    void submit(PoseStack m, SubmitNodeCollector out,AvatarRenderState a,int light,float t){
        if(t<=0 || a.isInvisible)return;
        var skin=RenderTypes.entityCutout(a.skin.body().texturePath());
        for(int side=0;side<2;side++)for(int part=0;part<2;part++){
            int sign=2*side-1;
            var p=part==0?ReadingPose.thigh(sign,t):ReadingPose.shin(sign,t);
            m.pushPose();
            m.translate(p.x()/16,p.y()/16,p.z()/16);
            m.rotate(Axis.YP.rotation(p.yaw()));
            m.rotate(Axis.XP.rotation(p.pitch()));
            if(part==1){
                m.translate(0,-0.028f,0);
                m.scale(1,1.10f,1);
            }
            out.submitModelPart(legs[side][part],m,skin,light,OverlayTexture.NO_OVERLAY,null,-1,a.outlineColor);
            if(side==0?a.showRightPants:a.showLeftPants)
                out.submitModelPart(legs[side][part+2],m,skin,light,OverlayTexture.NO_OVERLAY,null,-1,a.outlineColor);
            m.popPose();
        }
        float unfold=ReadingPose.smooth((t-0.23f)/0.56f);
        if(unfold<=0)return;
        float arm=ReadingPose.pitch(a,t);
        float y=ReadingPose.drop(t)+2.1f+8.7f*(float)Math.cos(arm)-1.31f*unfold;
        float z=-1.5f*ReadingPose.bend(t)-8.7f*(float)Math.sin(arm)-1.62f;
        m.pushPose();
        m.translate(0,y/16,z/16);
        m.rotate(Axis.XP.rotation(0.31f+0.37f*unfold));
        m.scale(0.25f*unfold,0.25f*unfold,0.25f);
        var level=net.minecraft.client.Minecraft.getInstance().level;
        Identifier texture=switch(level==null?-1:dev.cartobag.CartographerBag.dimensionCode(level)){
            case dev.cartobag.CartographerBag.NETHER -> NETHER;
            case dev.cartobag.CartographerBag.END -> END;
            default -> ATLAS;
        };
        out.submitModelPart(folio,m,RenderTypes.entityCutout(texture),light,OverlayTexture.NO_OVERLAY,null,-1,a.outlineColor);
        m.popPose();
    }
}
