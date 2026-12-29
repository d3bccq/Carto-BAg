package dev.cartobag.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

/** Model coordinates in skin pixels: down is +Y, forward is -Z. */
public final class ReadingPose {
    static float smooth(float t){
        t=Math.clamp(t,0f,1f);
        return t*t*(3-2*t);
    }
    static float bend(float t){ return smooth(t/0.86f); }
    static float lift(float t){ return smooth((t-0.08f)/0.90f); }
    static float drop(float t){
        double r=bend(t)*Math.PI/2;
        return (float)Math.max(0,12-12*Math.cos(r)-2.4*Math.sin(r));
    }
    static float breath(AvatarRenderState a){return (float)Math.sin(a.ageInTicks*0.105f)*0.095f;}
    static float pitch(AvatarRenderState a,float t){return (1.12f+breath(a)*0.045f)*lift(t);}
    record Bone(float x,float y,float z,float pitch,float yaw) {
        Bone end(float newPitch,float newYaw){
            float d=6*(float)Math.sin(pitch);
            return new Bone(x+d*(float)Math.sin(yaw),y+6*(float)Math.cos(pitch),
                    z+d*(float)Math.cos(yaw),newPitch,newYaw);
        }
    }
    static Bone thigh(int side,float t){
        float bend=bend(t);
        return new Bone(side*1.9f,12+drop(t),0,-(1.571f+(side==1?0.17f:0))*bend,-side*0.59f*bend);
    }
    static Bone shin(int side,float t){
        float bend=bend(t);
        return thigh(side,t).end(-(1.571f+(side==1?0.43f:0))*bend,
                side*1.35f*smooth((t-0.16f)/0.70f));
    }
    private static float mix(float from,float to,float f){return from+(to-from)*f;}
    private static void place(ModelPart p,float x,float y,float z,float rx,float ry,float rz,float f){
        p.setPos(mix(p.x,x,f),mix(p.y,y,f),mix(p.z,z,f));
        p.setRotation(mix(p.xRot,rx,f),mix(p.yRot,ry,f),mix(p.zRot,rz,f));
    }
    public static void animate(HumanoidModel<?> m,AvatarRenderState a){
        float t=Reader.phase(a);
        if(t<=0)return;
        float f=smooth(t*4), b=bend(t), u=lift(t), dy=drop(t);
        float breath=breath(a)*u;
        float lean=0.146f*b+breath*0.035f;
        float z=-12*(float)Math.sin(lean);
        float y=dy+12*(1-(float)Math.cos(lean));
        place(m.body,0,y,z,lean,0,0,f);
        place(m.head,0,y,z,mix(a.xRot*0.0174533f,0.77f+breath*0.11f,u),a.yRot*0.0174533f*(1-u),0,f);
        for(int side:new int[]{-1,1}){
            ModelPart arm=side==1?m.leftArm:m.rightArm;
            place(arm,5*side,y+2,z+0.28f,-pitch(a,t),-side*0.045f*u,
                    -side*(0.08f+0.22f*(float)Math.sin(u*Math.PI)),f);
            ModelPart leg=side==1?m.leftLeg:m.rightLeg;
            if(m instanceof PlayerModel skin && !skin.leftPants.isEmpty()){
                // The armour feature draws the two articulated skin segments instead.
                leg.visible=false;
            }else{
                boolean boots=m.body.isEmpty();
                var p=boots?shin(side,t):thigh(side,t);
                float d=boots?-6:0;
                leg.setPos(p.x+d*(float)(Math.sin(p.pitch)*Math.sin(p.yaw)),
                        p.y+d*(float)Math.cos(p.pitch),p.z+d*(float)(Math.sin(p.pitch)*Math.cos(p.yaw)));
                leg.setRotation(p.pitch,p.yaw,0);
                if(!boots)leg.yScale=0.56f;
            }
        }
    }
}
