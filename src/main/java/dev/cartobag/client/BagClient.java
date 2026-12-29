package dev.cartobag.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.cartobag.BagEquipment;
import dev.cartobag.PaperSupply;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.component.DataComponents;

public final class BagClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        AtlasClient.init();
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type,renderer,layers,context)->{
            if(!(renderer instanceof AvatarRenderer<?> parent))return;
            var bags=new net.minecraft.client.model.geom.ModelPart[8];
            for(int flags=0;flags<bags.length;flags++)
                bags[flags]=BagModel.bake((flags&1)!=0,(flags&2)!=0,(flags&4)!=0);
            var papers=new net.minecraft.client.model.geom.ModelPart[PaperSupply.MAX_UPGRADES];
            for(int i=0;i<papers.length;i++)papers[i]=BagModel.papers(i+1);
            var meters=new net.minecraft.client.model.geom.ModelPart[dev.cartobag.Odometer.TIERS];
            for(int i=0;i<meters.length;i++)meters[i]=BagModel.meter(i);
            var flag=BagModel.flag();
            var reading=new ReadingModel();
            // Compute the current torso transform without mutating a shared deferred model.
            var pose = new PlayerModel(context.bakeLayer(ModelLayers.PLAYER), false);
            layers.register(new RenderLayer<AvatarRenderState,PlayerModel>(parent){
                @Override public void submit(PoseStack matrices,SubmitNodeCollector out,int light,
                                              AvatarRenderState avatar,float yaw,float pitch){
                    int look=((Reader.State)avatar).cartobag$look();
                    if((look & BagEquipment.WORN)==0 || avatar.isSpectator)return;
                    float t=Reader.phase(avatar);
                    reading.submit(matrices,out,avatar,light,t);
                    var bag=bags[look & 7];
                    pose.setupAnim(avatar);
                    float seat=ReadingPose.bend(t);
                    var motion=BagMotion.pose(avatar,pose,seat);
                    boolean armored=!avatar.chestEquipment.isEmpty() && !avatar.chestEquipment.has(DataComponents.GLIDER);
                    matrices.pushPose();
                    pose.body.translateAndRotate(matrices);
                    matrices.scale(0.25f,0.25f,0.25f);
                    BagModel.straps(matrices,out,bag,light,avatar.outlineColor,motion,seat,armored);
                    matrices.translate(motion.x()/16,motion.y()/16,motion.z()/16);
                    matrices.rotate(motion.rotation());
                    BagModel.submit(matrices,out,bag.getChild("satchel"),light,avatar.outlineColor);
                    int level=(look>>>BagEquipment.PAPER_SHIFT)&BagEquipment.PAPER_MASK;
                    int dial=look>>>BagEquipment.METER_SHIFT;
                    if(dial>0 && dial<=meters.length)
                        BagModel.submit(matrices,out,meters[dial-1],light,avatar.outlineColor);
                    if((look & BagEquipment.FLAG)!=0)
                        BagModel.submit(matrices,out,flag,light,avatar.outlineColor);
                    if(level>0)BagModel.submit(matrices,out,papers[level-1],light,avatar.outlineColor);
                    matrices.popPose();
                }
            });
        });
    }
}
