package dev.cartobag.client;

import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/** Per-wearer pendulum. Time is in game ticks, angles in radians, positions in quarter skin pixels. */
public final class BagMotion {
    private float time=Float.NaN,leg,heading,forward,side,vertical;
    private double x,y,z;
    private float pitch,roll,bob,pitchRate,rollRate,bobRate;

    record Pose(float x,float y,float z,Quaternionf rotation) {}

    static Pose pose(AvatarRenderState a,PlayerModel model,float seat){
        var swing=((Reader.State)a).cartobag$swing();
        float pitch=0,roll=0,bob=0;
        if(swing!=null){
            boolean free=!a.isPassenger && !a.isVisuallySwimming && !a.isFallFlying
                    && a.deathTime==0 && seat<1;
            if(free){
                float leg=(float)Math.sin(model.rightLeg.xRot-model.body.xRot);
                swing.step(a,leg);
                float weight=(1-seat)*(a.isCrouching?0.65f:1f);
                pitch=weight*swing.pitch;
                roll=weight*swing.roll;
                bob=weight*swing.bob;
            }else swing.time=Float.NaN;
        }
        // Pivot at the top of the pouch. A shorter excursion at the rings keeps the strap taut.
        float x=-24.8f-1.7f*seat-5*roll;
        float y=52-24*seat+bob-5*(pitch*pitch+roll*roll);
        float z=-7.5f+9*seat+5*pitch;
        var rotation=new Quaternionf().rotateZ(roll).rotateX(pitch).rotateY(-2.14f-0.18f*pitch);
        return new Pose(x,y,z,rotation);
    }

    private void step(AvatarRenderState a,float thigh){
        float dt=a.ageInTicks-time;
        if(dt==0)return; // Repeated render passes and paused frames.
        double dx=a.x-x,dy=a.y-y,dz=a.z-z;
        float turn=Mth.wrapDegrees(a.bodyRot-heading);
        time=a.ageInTicks; heading=a.bodyRot;
        x=a.x;y=a.y;z=a.z;
        if(!(dt>0 && dt<=3) || dx*dx+dy*dy+dz*dz>4*dt*dt){
            // First sight, a teleport, or a player returning after being culled.
            pitch=roll=bob=pitchRate=rollRate=bobRate=forward=side=vertical=0;
            leg=thigh;
            return;
        }
        double angle=Math.toRadians(heading);
        float f=(float)Math.clamp((dz*Math.cos(angle)-dx*Math.sin(angle))/dt,-0.4f,0.4f);
        float s=(float)Math.clamp((dx*Math.cos(angle)+dz*Math.sin(angle))/dt,-0.35f,0.35f);
        float v=(float)Math.clamp(dy/dt,-0.65f,0.45f);
        // Velocity changes kick the pendulum on starts, turns, jumps and landings.
        pitchRate+=0.38f*(f-forward)-0.002f*Math.clamp(turn,-40f*dt,40f*dt);
        rollRate+=0.26f*(s-side);
        bobRate+=3.4f*(v-vertical);
        forward=f;side=s;vertical=v;

        int count=(int)Math.ceil(dt*8);
        float h=dt/count;
        for(int i=1;i<=count;i++){
            float l=leg+(thigh-leg)*i/count;
            float oldStop=stop(leg+(thigh-leg)*(i-1)/count,pitch);
            pitchRate+=h*(0.41f*(0.20f*l-pitch)-0.57f*pitchRate);
            rollRate+=h*(0.36f*(-0.045f-roll)-0.40f*rollRate);
            bobRate+=h*(0.64f*(-1.65f*l*l-bob)-0.63f*bobRate);
            pitch=Math.clamp(pitch+h*pitchRate,-0.37f,0.37f);
            bob=Math.clamp(bob+h*bobRate,-3.4f,2.4f);
            roll=Math.min(0.29f,roll+h*rollRate);
            // Resolve against the moving thigh, giving back only part of the impact speed.
            float limit=stop(l,pitch);
            if(roll<limit){
                float speed=(limit-oldStop)/h;
                roll=limit;
                rollRate=Math.clamp(speed+0.30f*Math.max(0,speed-rollRate),0f,0.13f);
                if(rollRate<0.003f)rollRate=0;
            }
        }
        leg=thigh;
    }

    // Side contact at the inner edge, 20 units below the rings. The leg can pass
    // behind the pouch, but pushes it out as the thigh swings forward under it.
    private static float stop(float thigh,float pitch){
        float gap=Math.abs(-13f+25f*pitch-22f*thigh);
        float overlap=1-ReadingPose.smooth((gap-8.5f)/11f);
        return -0.05f+overlap*(0.09f+0.08f*Math.max(0,-thigh));
    }
}
