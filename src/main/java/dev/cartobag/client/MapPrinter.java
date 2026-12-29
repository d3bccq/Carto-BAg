package dev.cartobag.client;

import dev.cartobag.MapExport;
import net.minecraft.world.level.material.MapColor;
import static net.minecraft.world.level.material.MapColor.Brightness.HIGH;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.concurrent.CompletableFuture;

/** Turn the explored pixels of a vanilla-aligned square into a 128x128 map. */
final class MapPrinter {
    private static long nextClick;
    private static int sequence;
    private static final byte[] PENCIL_COLORS={
        MapColor.COLOR_RED.getPackedId(HIGH), MapColor.COLOR_YELLOW.getPackedId(HIGH),
        MapColor.DIAMOND.getPackedId(HIGH), MapColor.SNOW.getPackedId(HIGH),
        MapColor.COLOR_BLACK.getPackedId(HIGH)
    };

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(MapExport.Result.TYPE,(reply,context)->
                feedback(context.client(),reply.status(),reply.scale()));
    }
    private static void feedback(Minecraft mc,int status,int scale) {
        String key=switch(status) {
            case MapExport.OK -> "success";
            case MapExport.FULL -> "full";
            case MapExport.EMPTY -> "empty";
            case MapExport.WAIT -> "wait";
            case MapExport.NO_PAPER -> "paper";
            case 5 -> "busy";
            case 6 -> "offline";
            default -> "failed";
        };
        Component message=Component.translatable("cartobag.export."+key,status==MapExport.NO_PAPER?dev.cartobag.PaperSupply.PRINT:1<<scale);
        if (mc.gui.screen() instanceof AtlasScreen screen) screen.notice(message,status);
        else if (mc.player!=null) mc.gui.hud.setOverlayMessage(message,false);
    }

    static void print(Minecraft mc,Survey survey,Sketch sketch,java.util.UUID pencilId,int x,int z,int scale) {
        if(!AtlasClient.wearing(mc) || mc.getConnection()==null) return;
        if(!ClientPlayNetworking.canSend(MapExport.Request.TYPE)) {
            feedback(mc,6,scale); return;
        }
        if(mc.player.getInventory().getFreeSlot()<0) {
            feedback(mc,MapExport.FULL,scale); return;
        }
        long now=System.nanoTime();
        if(now<nextClick) return;
        nextClick=now+300_000_000L;
        int ticket=++sequence;
        var world=mc.level;
        int factor=1<<scale;
        // Vanilla grids begin 64 blocks before a tile boundary, including at negative X/Z.
        int left=MapExport.origin(x,scale),top=MapExport.origin(z,scale);
        int tx=left>>7,tz=top>>7;
        byte[] ink=sketch==null?null:sketch.overlay(left,top,factor,PENCIL_COLORS);
        int side=factor+1;
        Survey.Tile[] source=new Survey.Tile[side*side];
        CompletableFuture<?>[] loads=new CompletableFuture<?>[source.length];
        for(int i=0;i<source.length;i++) {
            source[i]=survey.tile(tx+i%side,tz+i/side);
            loads[i]=source[i].loading;
        }
        feedback(mc,5,scale);
        // Wait for disk reads, then snapshot on the client thread. Never access world
        // data from the worker, or send the result into a different game session.
        CompletableFuture.allOf(loads).thenApplyAsync(ignored -> {
            byte[][] snapshot=new byte[source.length][];
            for(int i=0;i<source.length;i++){
                var tile=source[i];
                if(tile.ready() && tile.revision>0) snapshot[i]=tile.pixels.clone();
            }
            return snapshot;
        },mc).thenApplyAsync(pages -> raster(pages,factor)).whenCompleteAsync((pixels,error)->{
            if(ticket!=sequence || mc.level!=world || mc.getConnection()==null) return;
            if(error!=null || !AtlasClient.wearing(mc)) { feedback(mc,MapExport.INVALID,scale); return; }
            if(pixels==null) { feedback(mc,MapExport.EMPTY,scale); return; }
            if(ink!=null){
                for(int i=0;i<pixels.length;i++)if(ink[i]!=0)pixels[i]=ink[i];
            }
            ClientPlayNetworking.send(new MapExport.Request(x,z,scale,pixels,ink==null?null:pencilId,survey.dimension));
        },mc);
    }

    static byte[] raster(byte[][] pages,int factor) {
        int side=factor+1;
        byte[] result=new byte[MapExport.PIXELS];
        int[] counts=new int[256], used=new int[256];
        boolean any=false;
        // All supported footprints divide both 64 and 128, so no output pixel crosses a tile.
        for(int row=0;row<128;row++) for(int col=0;col<128;col++) {
            int x=64+col*factor,z=64+row*factor;
            byte[] page=pages[(z>>7)*side+(x>>7)];
            if(page==null) continue;
            int start=(z&127)*128+(x&127),best=0,n=0;
            for(int j=0;j<factor;j++) for(int i=0;i<factor;i++) {
                int color=page[start+j*128+i]&255;
                if(color==0) continue;
                if(counts[color]++==0)used[n++]=color;
                if(counts[color]>counts[best]) best=color;
            }
            for(int k=0;k<n;k++)counts[used[k]]=0;
            if(best!=0){result[row*128+col]=(byte)best;any=true;}
        }
        return any?result:null;
    }
}
