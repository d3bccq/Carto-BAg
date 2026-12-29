package dev.cartobag.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;

/** Block sprites keep their resource-pack pixels and vanilla animated frames. */
enum ScrollFrame {
    NETHER("soul_sand","crimson_stem","warped_stem","crimson_stem_top","warped_stem_top"),
    END("end_stone","purpur_pillar_side","purpur_pillar_side","purpur_pillar_top","purpur_pillar_top");

    private final Identifier trim,leftStem,rightStem,leftCap,rightCap;
    ScrollFrame(String trim,String left,String right,String capA,String capB){
        this.trim=block(trim);
        leftStem=block(left); rightStem=block(right);
        leftCap=block(capA); rightCap=block(capB);
    }
    private static final int OUTLINE=0xff150f19;
    private static Identifier block(String name){return Identifier.withDefaultNamespace("block/"+name);}
    private static TextureAtlasSprite sprite(Identifier id){
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getSprite(id);
    }

    void trim(GuiGraphicsExtractor g,int origin,int left,int right,int top,int bottom,int b){
        var edge=sprite(trim);
        int size=2*b;
        // Clip at the moving spools. The grain stays registered with the open page.
        int first=left-Math.floorMod(left-origin,size);
        g.fill(left,top-b-1,right,bottom+b+2,OUTLINE);
        g.enableScissor(left,top-b,right,top);
        for(int x=first;x<right;x+=size)g.blitSprite(GuiPipeline.TEXTURED,edge,x,top-b,size,size);
        g.disableScissor();
        g.enableScissor(left,bottom,right,bottom+b);
        for(int x=first;x<right;x+=size)g.blitSprite(GuiPipeline.TEXTURED,edge,x,bottom-b,size,size);
        g.disableScissor();
        if(this==END){
            // The trim slides beneath the rollers while the inlays stay fixed to the sheet.
            g.enableScissor(left,top-b,right,bottom+b);
            for(int y:new int[]{top-b,bottom}){
                g.fill(left,y,right,y+1,0xff653c7c);
                g.fill(left,y+b-1,right,y+b,0xff301937);
                int step=6*b;
                int start=left+Math.floorMod(origin+step/2-left,step);
                int k=Math.max(1,b/5),mid=y+b/2;
                for(int cx=start;cx<right;cx+=step){
                    g.fill(cx-3*k,mid-k,cx+3*k,mid+k,0xff2c1a3d);
                    g.fill(cx-2*k,mid-2*k,cx+2*k,mid+2*k,0xff2c1a3d);
                    g.fill(cx-2*k,mid-k,cx+2*k,mid+k,0xff36bba6);
                    g.fill(cx-k,mid-2*k,cx+k,mid+2*k,0xff187974);
                    g.fill(cx-k,mid-k,cx+k,mid+k,0xffb8ffe3);
                }
            }
            g.disableScissor();
            return;
        }
        g.fill(left,top-b,right,top-b+1,0x66eeb377);
        g.fill(left,top-1,right,top,0xff24151a);
        g.fill(left,bottom,right,bottom+1,0xff24151a);
        g.fill(left,bottom+1,right,bottom+2,0x52edb872);
        g.fill(left,bottom+b-1,right,bottom+b,0x990f0a14);
    }

    void roller(GuiGraphicsExtractor g,int x,int top,int bottom,int r,int border,boolean left){
        var stem=sprite(left?leftStem:rightStem);
        var rings=sprite(left?leftCap:rightCap);
        int l=x-r,h=x+r,cap=2*border;
        int a=top-border,z=bottom+border;
        g.fill(l-1,top-cap,h+1,bottom+cap,OUTLINE);
        // Keep the spacing along the shaft constant while the roll grows thicker.
        g.enableScissor(l,a,h,z);
        for(int y=a;y<z;y+=cap)g.blitSprite(GuiPipeline.TEXTURED,stem,l,y,2*r,cap);
        g.disableScissor();
        g.blitSprite(GuiPipeline.TEXTURED,rings,l,top-cap+1,2*r,border);
        g.blitSprite(GuiPipeline.TEXTURED,rings,l,z-1,2*r,border);
        // Cylindrical lighting and two narrow collars.
        g.fill(l,top-cap+1,l+Math.max(1,r/4),bottom+cap-1,0x5c100a1a);
        g.fill(l+r/2,top-cap+1,l+r/2+Math.max(1,r/3),bottom+cap-1,
                this==END?0x61ffcdff:left?0x46ff8d96:0x4661ffe7);
        g.fill(h-r/2,top-cap+1,h,bottom+cap-1,0x64090012);
        g.fill(h-1,top-cap+1,h,bottom+cap-1,0x85090010);
        collar(g,l,h,a,r);
        collar(g,l,h,z,r);
    }

    private void collar(GuiGraphicsExtractor g,int l,int h,int y,int r){
        int band=Math.max(1,r/6);
        g.fill(l-1,y-band-1,h+1,y+band+1,OUTLINE);
        if(this==END){
            g.fill(l,y-band,h,y+band,0xff4e2b6a);
            g.fill(l+1,y-band,h-r/2,y+band,0xffb282da);
            g.fill(l+r/2,y-band,l+r,y+band,0xfff6daff);
            g.fill(l+r-band,y-2*band,l+r+band,y+2*band,0xff7bffdc);
            return;
        }
        g.fill(l,y-band,h,y+band,0xff99502b);
        g.fill(l+1,y-band,h-r/2,y+band,0xffd99042);
        g.fill(l+r/2,y-band,l+r,y+band,0xffffdc83);
    }
}
