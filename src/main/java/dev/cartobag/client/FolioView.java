package dev.cartobag.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import org.joml.Matrix3x2f;

/** Geometry of an open folio, in scaled GUI coordinates. The page and its hit tests
 * share a transform. Once the lifting motion ends the paper is completely steady. */
final class FolioView {
    static final float OPEN=0.64f,CLOSE=0.44f;
    private final ScrollFrame frame;
    FolioView(int dimension){
        frame=switch(dimension){
            case dev.cartobag.CartographerBag.NETHER -> ScrollFrame.NETHER;
            case dev.cartobag.CartographerBag.END -> ScrollFrame.END;
            default -> null;
        };
    }

    private final long start=System.nanoTime();
    private long closingAt, lastFrame=start;
    private float turn, t, seconds, spreadLeft, spreadRight;
    private int left,right,radius;
    private float pullX,pullY,leanX,leanY;

    private float phase(long now){
        return closing()?Math.max(0,turn-(now-closingAt)*1e-9f/CLOSE)
                :Math.min(1,(now-start)*1e-9f/OPEN);
    }
    float phase(){return phase(System.nanoTime());}
    boolean closing(){return closingAt!=0;}
    boolean moving(){return closing() || phase()<1;}
    void close(){
        if(closing())return;
        long now=System.nanoTime();
        turn=phase(now);
        closingAt=now;
    }
    void nudge(double dx,double dy){
        pullX=(float)Math.clamp(pullX+dx,-1f,1f);
        pullY=(float)Math.clamp(pullY+dy,-1f,1f);
    }
    private static float ease(float t,float from,float to){
        return ReadingPose.smooth((t-from)/(to-from));
    }
    private void sample(){
        long now=System.nanoTime();
        t=phase(now);
        seconds=(now-start)*1e-9f;
        float dt=(now-lastFrame)*1e-9f;
        lastFrame=now;
        // Decaying input with a short follow-through, independent of the frame rate.
        float decay=(float)Math.exp(-10*dt);
        leanX=decay*(leanX+26*dt*pullX);
        leanY=decay*(leanY+26*dt*pullY);
        pullX*=decay;
        pullY*=decay;
        spreadLeft=ease(t,0.34f,0.91f);
        spreadRight=ease(t,0.40f,0.98f);
    }

    int w,h,x,y;
    float scale;
    private int border;
    void resize(int width,int height){
        int side=Math.round(Math.min(width*0.12f,height*0.196f));
        int top=Math.round(height*0.093f);
        border=Math.max(4,Math.round(height*0.021f));
        scale=Math.min(1f,Math.min((width-2*side)/321f,(height-2*top)/209f));
        w=(int)((width-2*side)/scale);
        h=(int)((height-2*top)/scale);
        x=Math.round((width-w*scale)/2);
        y=Math.round((height-h*scale)/2);
    }
    double px(double screen){return (screen-x)/scale;}
    double py(double screen){return (screen-y)/scale;}
    void begin(GuiGraphicsExtractor g,int width,int height){
        sample();
        int dark=(int)(102*ease(t,0.20f,0.94f));
        g.fillGradient(0,0,width,height,(dark<<24)|0x101922,((dark*3/2)<<24)|0x110e0a);
        float down=1-ease(t,0.14f,0.69f);
        float curl=1-(spreadLeft+spreadRight)*0.5f;
        float settle=ease(t,0.46f,0.72f)*(1-ease(t,0.72f,1));
        g.pose().pushMatrix();
        g.pose().translate(width*(0.5f+0.09f*down),height*(0.5f+0.77f*down-0.016f*settle));
        g.pose().scale(1-0.12f*down,1-0.36f*down-0.065f*curl);
        g.pose().translate(-width*0.5f,-height*0.5f);
        // The paper passes under the spools at its actual scale. Only its exposed area changes.
        left=x+Math.round((width/2f-x-1)*(1-spreadLeft));
        right=width-x-Math.round((width/2f-x-1)*(1-spreadRight));
        radius=border+Math.round(border*0.64f*curl);
        int bottom=height-y,b=border;
        g.fill(left-b,y-b+5,right+b,bottom+b+6,0x660b0b0b);
        if(frame!=null)frame.trim(g,x,left,right,y,bottom,b);
        else parchment(g,bottom,b);
        g.enableScissor(left,y,right,bottom);
        g.pose().pushMatrix();
        g.pose().translate(x,y).scale(scale);
    }
    private void parchment(GuiGraphicsExtractor g,int bottom,int b){
        g.fill(left-b,y-b-1,right+b,bottom+b+2,0xff4a281d);
        g.fill(left-b,y-b,right+b,bottom+b,0xffc08a4e);
        g.fill(left-b+1,y-b+1,right+b-1,bottom+b-1,0xfff1d299);
        g.fill(left-1,y-1,right+1,bottom+1,0xff795738);
        for(int k=left+Math.floorMod(x-left,3);k<right-8;k+=3){
            int s=Math.floorMod(k*593+(k>>3),13);
            if(s<4){
                g.fill(k,y-b+1,k+3,y-b+2+s/2,0xffffe8b6);
                g.fill(k,bottom+2,k+4,bottom+3,0xffe6bb7d);
            }
        }
    }
    private static void roll(GuiGraphicsExtractor g,int x,int top,int bottom,int b){
        g.fill(x-b-1,top-b*2,x+b+1,bottom+b*2,0xff3c2219);
        g.fill(x-b,top-b*2+1,x+b,bottom+b*2-1,0xff99552e);
        g.fill(x-b,top-b,x+b,bottom+b,0xffb78047);
        g.fill(x-b+1,top-b,x+b/2,bottom+b,0xffe5b975);
        g.fill(x-b/2,top-b,x,bottom+b,0xffffe7af);
        for(int y:new int[]{top-b-2,bottom+b-2}){
            g.fill(x-b-1,y-1,x+b+1,y+5,0xff482818);
            g.fill(x-b,y,x+b,y+4,0xffca822b);
            g.fill(x-b+1,y,x+b/2,y+3,0xffffce65);
            g.fill(x-b/2,y,x,y+3,0xffffedaf);
        }
    }
    void end(GuiGraphicsExtractor g,int width,int height){
        g.pose().popMatrix();
        g.disableScissor();
        int bottom=height-y;
        if(frame!=null){
            frame.roller(g,left-radius,y,bottom,radius,border,true);
            frame.roller(g,right+radius,y,bottom,radius,border,false);
        }else{
            roll(g,left-radius,y,bottom,radius);
            roll(g,right+radius,y,bottom,radius);
        }
        float wrist=Math.min(x*0.96f,height*0.19f);
        hand(g,-1,left,height,wrist,spreadLeft);
        hand(g,1,right,height,wrist,spreadRight);
        g.pose().popMatrix();
    }
    // Project the end, outside and inside planes of a cuboid from the live skin.
    // UV coordinates are in skin pixels, independent of the uploaded resolution.
    private void hand(GuiGraphicsExtractor g,int side,int edge,int height,float size,float spread){
        float curl=1-spread;
        float reach=4*spread*curl;
        float breath=(float)Math.sin(seconds*2.18f+side*0.49f);
        float shift=(float)Math.sin(seconds*3.1f+side*1.1f);
        float tilt=breath*0.034f+leanY*0.10f+side*leanX*0.08f;
        float x=edge+side*radius*(0.19f+0.26f*curl+0.10f*shift+0.12f*side*leanX);
        float y=height*0.684f+size*(0.066f*breath+0.023f*shift+0.14f*leanY
                +side*(0.38f*curl+0.12f*reach+0.09f*leanX)-0.22f*reach);
        size*=1+0.09f*curl+0.055f*reach+0.014f*breath;
        var player=Minecraft.getInstance().player;
        var skin=player.getSkin();
        Identifier texture=skin.body().texturePath();
        boolean left=side<0;
        boolean sleeve=player.isModelPartShown(left?PlayerModelPart.LEFT_SLEEVE:PlayerModelPart.RIGHT_SLEEVE);
        int a=skin.model()==PlayerModelType.SLIM?3:4;
        int u=left?32:40,v=left?48:16;
        // Use the skin's real texel count for UVs, but keep a broad grip on both models.
        float width=a==3?0.81f:0.86f;
        g.pose().pushMatrix();
        g.pose().translate(x,y).scale(size,size);
        // Parallel projection of the three principal axes. The long edge runs
        // down towards the viewer and out of frame, away from the controls.
        float ax=side*width, ay=width*(0.29f-0.53f*curl+tilt-0.13f*reach);
        float bx=side*(0.14f+0.12f*reach-0.05f*curl),by=-0.45f-0.16f*reach+tilt;
        float cx=side*(0.48f+1.46f*curl+0.41f*reach+tilt),cy=2.36f-0.38f*curl;
        for(int layer=0;layer<=(sleeve?1:0);layer++){
            int i=u+(layer==1 && left?16:0),j=v+(layer==1 && !left?16:0);
            face(g,texture,i+4+a,j,a,4,0,0,ax,ay,bx,by,0xfffff4e4);
            face(g,texture,i+4,j+4,a,12,0,0,ax,ay,cx,cy,0xffe1d9d0);
            face(g,texture,left?i+4+a:i,j+4,4,12,ax,ay,bx,by,cx,cy,0xffa8a1a0);
        }
        g.pose().popMatrix();
    }
    private static void face(GuiGraphicsExtractor g,Identifier texture,int u,int v,int w,int h,
            float x,float y,float ax,float ay,float bx,float by,int tint){
        // Keep vertex winding consistent on mirrored hands.
        if(ax*by-ay*bx<0){
            x+=ax;y+=ay;ax=-ax;ay=-ay;u+=w;w=-w;
        }
        g.pose().pushMatrix();
        g.pose().mul(new Matrix3x2f(ax,ay,bx,by,x,y));
        g.blit(GuiPipeline.TEXTURED,texture,0,0,(float)u,(float)(v+h),1,1,w,-h,64,64,tint);
        g.pose().popMatrix();
    }
}
