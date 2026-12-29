package dev.cartobag.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;

/** A dedicated equipment cell without changing the slot numbers in the vanilla inventory protocol. */
public final class BagSlot {
    private static boolean creative(){
        return Minecraft.getInstance().gui.screen() instanceof CreativeModeInventoryScreen;
    }
    private static int x(int left){return left+(creative()?128:77);}
    private static int y(int top){return top+(creative()?20:42);}

    private static boolean contains(int x,int y,double mx,double my){
        return mx>=x-1 && mx<x+17 && my>=y-1 && my<y+17;
    }
    public static boolean click(int left,int top,double mx,double my,boolean leftClick){
        if(!PaperClient.inventoryOpen() || !contains(x(left),y(top),mx,my))return false;
        if(leftClick)PaperClient.slotClick();
        return true;
    }

    public static void draw(GuiGraphicsExtractor g,int left,int top){
        if(!PaperClient.inventoryOpen())return;
        int x=x(left),y=y(top);
        var stack=PaperClient.bag();
        g.fill(x-1,y-1,x+17,y+17,0xff373737);
        g.fill(x,y,x+17,y+17,0xffffffff);
        g.fill(x,y,x+16,y+16,0xff8b8b8b);
        if(stack.isEmpty()){
            // Monochrome silhouette for the vacant cell.
            int c=0xff505050;
            g.fill(x+5,y+1,x+11,y+3,c);
            g.fill(x+3,y+3,x+5,y+6,c);
            g.fill(x+11,y+3,x+13,y+6,c);
            g.fill(x+2,y+5,x+14,y+10,c);
            g.fill(x+3,y+11,x+13,y+15,c);
            g.fill(x+7,y+9,x+9,y+12,0xff8b8b8b);
        }else g.item(stack,x,y);
        if(!contains(x,y,g.mouseX(),g.mouseY()))return;
        g.fill(x,y,x+16,y+16,0x80ffffff);
        if(!PaperClient.inInventory())return;
        var font=Minecraft.getInstance().font;
        if(stack.isEmpty())g.setTooltipForNextFrame(font,Component.translatable("cartobag.slot.empty"),g.mouseX(),g.mouseY());
        else g.setTooltipForNextFrame(font,stack,g.mouseX(),g.mouseY());
    }
}
