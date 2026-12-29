package dev.cartobag.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.MapColor;
import java.util.HashMap;
import dev.cartobag.MapExport;
import dev.cartobag.CartographerBag;
import dev.cartobag.Pencil;
import dev.cartobag.Flags;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import dev.cartobag.PaperSupply;
import dev.cartobag.BagPatch;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static dev.cartobag.client.Survey.SIZE;

final class AtlasScreen extends Screen {
    private static final int INK=0xff182126, BORDER=0xffa87c4e, GOLD=0xffffcd80,
            IVORY=0xffffefd2, MUTED=0xffc9c2ac;
    private static final int[] PALETTE = new int[256];
    static {
        for (int i=1;i<256;i++) PALETTE[i]=MapColor.getColorFromPackedId(i);
        tint(MapColor.WATER,0x357ba4,0x489aba,0x61b2c4,0x28618c);
        tint(MapColor.GRASS,0x759348,0x93b65e,0xb3ce78,0x5b7138);
        tint(MapColor.PLANT,0x315f40,0x48834c,0x6c9c51,0x264e3e);
        tint(MapColor.SAND,0xc9ae7a,0xe0ca94,0xf6e4ad,0xb09a67);
    }
    private static void tint(MapColor color,int low,int normal,int high,int lowest) {
        int[] palette = {low,normal,high,lowest};
        for (var shade : MapColor.Brightness.values())
            PALETTE[color.getPackedId(shade)&255] = 0xff000000 | palette[shade.ordinal()];
    }

    private static int lastZoom=0, lastPrintScale=0;
    private int printScale=lastPrintScale;
    private boolean pressed;
    private double downX,downY;
    private int downBlockX,downBlockZ;
    private Component notice;
    private int noticeColor;
    private long noticeUntil;
    private final Survey survey;
    private final java.util.UUID pencilId=Pencil.id(PaperClient.bag());
    private final ItemStack pencilIcon=new ItemStack(CartographerBag.pencil);
    private final java.util.UUID flagId=Flags.id(PaperClient.bag());
    private final ItemStack flagIcon=new ItemStack(CartographerBag.flag);
    private MeterView meter;
    private final ItemStack meterIcon=new ItemStack(BagPatch.ODOMETER.item());
    private final int dimension;
    private static final Flags.Color[] COLORS=Flags.Color.values();
    private java.util.List<Flags.Pin> pins=java.util.List.of();
    private net.minecraft.world.item.component.CustomData lastData;
    private boolean placing;
    private PinEditor editor;
    private Sketch sketch;
    private boolean drawing, marking, asking, closeAfterAnswer;
    private int tool;
    private static final int ERASER=5, UNDO=6;
    private final FolioView folio;
    private int mx(GuiGraphicsExtractor g){return editor!=null || asking || folio.moving()?-100:(int)Math.floor(folio.px(g.mouseX()));}
    private int my(GuiGraphicsExtractor g){return editor!=null || asking || folio.moving()?-100:(int)Math.floor(folio.py(g.mouseY()));}
    private final HashMap<Long,Sheet> visible = new HashMap<>();
    private double centerX,centerZ;
    private int zoom=lastZoom,frame;
    private boolean following=true, dragging;

    AtlasScreen(Survey survey) {
        super(Component.translatable(survey.nether?"cartobag.nether.title":survey.end?"cartobag.end.title":"cartobag.title"));
        this.survey=survey;
        dimension=survey.nether?CartographerBag.NETHER:survey.end?CartographerBag.END:CartographerBag.OVERWORLD;
        refreshBag();
        this.folio=new FolioView(dimension);
        if(pencilId!=null){
            try{sketch=survey.sketch(pencilId);}
            catch(java.io.IOException ex){sketchError("invalid",ex);}
        }
        recenter();
    }
    boolean uses(Survey current) { return survey==current && java.util.Objects.equals(flagId,Flags.id(PaperClient.bag())) && java.util.Objects.equals(pencilId,Pencil.id(PaperClient.bag())); }
    private void recenter() {
        following=true;
        centerX=minecraft.player.getX();
        centerZ=minecraft.player.getZ();
    }
    private double scale() {return Math.scalb(1.0,zoom);}
    private double xAt(double x){return centerX+(x-folio.w/2.0)/scale();}
    private double zAt(double y){return centerZ+(y-folio.h/2.0)/scale();}
    private int sx(double x){return (int)Math.round(folio.w/2.0+(x-centerX)*scale());}
    private int sy(double z){return (int)Math.round(folio.h/2.0+(z-centerZ)*scale());}

    // Only tiles in the viewport own graphics resources. Terrain lives independently of the screen.
    private static final class Sheet {
        TextureResources texture;
        int revision=-1,frame;
        Survey.Tile source;
        void update(Survey.Tile tile) {
            if (source==tile && revision==tile.revision) return;
            try(var image=new NativeImage(SIZE,SIZE,false)) {
                for (int i=0;i<tile.pixels.length;i++)
                    image.setPixel(i%SIZE,i/SIZE,PALETTE[tile.pixels[i]&255]);
                if(texture==null) texture=TextureResources.from2dImage(()->"cartobag/map",image);
                else image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(),texture.texture());
            }
            source=tile;
            revision=tile.revision;
        }
    }

    private void drawTerrain(GuiGraphicsExtractor g) {
        frame++;
        g.fill(0,0,folio.w,folio.h,0xff253337);
        int step=(int)(SIZE*scale());
        int startX=(int)Math.floor(xAt(0)/SIZE),startZ=(int)Math.floor(zAt(0)/SIZE);
        int endX=(int)Math.floor(xAt(folio.w)/SIZE),endZ=(int)Math.floor(zAt(folio.h)/SIZE);
        int grid=step;
        while(grid>112)grid/=2;
        int left=Math.floorMod(sx(startX*SIZE),grid),top=Math.floorMod(sy(startZ*SIZE),grid);
        for(int x=left;x<folio.w;x+=grid)g.fill(x,0,x+1,folio.h,0xff304144);
        for(int y=top;y<folio.h;y+=grid)g.fill(0,y,folio.w,y+1,0xff304144);
        for(int x=startX;x<=endX;x++)for(int z=startZ;z<=endZ;z++){
            Survey.Tile tile=survey.tile(x,z);
            if(!tile.ready() || tile.revision==0) continue;
            var sheet=visible.computeIfAbsent(Survey.key(x,z),k->new Sheet());
            sheet.frame=frame;
            sheet.update(tile);
            int px=sx(x*SIZE),py=sy(z*SIZE);
            var tex=sheet.texture;
            g.blit(tex.textureView(),tex.sampler(),px,py,px+step,py+step,0,1,0,1);
        }
        visible.values().removeIf(s->{
            if(s.frame+2>=frame)return false;
            s.texture.close();
            return true;
        });
    }
    // Bound the view below the tile-cache capacity even at 4K and GUI scale 1.
    private int minZoom() {
        int z = -2;
        while (z < 4) {
            int span = (int)Math.scalb((double)SIZE,z);
            if ((folio.w/span+2L)*(folio.h/span+2L) <= 480L) break;
            z++;
        }
        return z;
    }

    @Override protected void init() {
        folio.resize(width,height);
        if(editor!=null)editor.layout();
        zoom = Math.max(zoom,minZoom());
        cancelInput();
    }

    void notice(Component message,int status) {
        notice=message;
        noticeColor=status==MapExport.OK ? 0xffaeecaf : status==5 ? IVORY : GOLD;
        noticeUntil=System.nanoTime()+2_400_000_000L;
    }

    private void sketchError(String key,java.io.IOException ex){
        System.getLogger("cartobag").log(System.Logger.Level.ERROR,"Sketch "+key,ex);
        minecraft.gui.hud.setOverlayMessage(Component.translatable("cartobag.pencil."+key),false);
        notice(Component.translatable("cartobag.pencil."+key),0);
    }
    private void saveSketch(){
        if(sketch==null)return;
        try{sketch.save();}
        catch(java.io.IOException ex){sketchError("error",ex);}
    }
    private void finishDrawing(boolean close){
        cancelInput();
        if(sketch.pending()){
            asking=true;
            closeAfterAnswer=close;
            return;
        }
        drawing=false;
        saveSketch();
        if(close)startClose();
    }
    float phase(){return folio.phase();}
    boolean closing(){return folio.closing();}
    private void startClose(){
        cancelInput();
        folio.close();
    }
    @Override public void tick(){
        super.tick();
        refreshBag();
        if(closing() && phase()<=0 && minecraft.gui.screen()==this)super.onClose();
    }
    @Override public void onClose(){
        if(closing())return;
        // A forced close (bag removed, dimension change) keeps unfinished marks private.
        if(drawing && usesCurrentBag()){
            if(!asking)finishDrawing(true);
        }else startClose();
    }
    private boolean usesCurrentBag(){
        return AtlasClient.wearing(minecraft) && minecraft.level!=null
                && dev.cartobag.CartographerBag.canMap(minecraft.level,PaperClient.bag())
                && java.util.Objects.equals(pencilId,Pencil.id(PaperClient.bag()));
    }
    private int answerAt(double x,double y){
        int left=folio.w/2-102,top=folio.h/2+14;
        if(y<top || y>=top+23)return -1;
        if(x>=left && x<left+98)return 0;
        return x>=left+106 && x<left+204?1:-1;
    }
    private void answer(int which){
        if(which<0)return;
        sketch.finish(which==0);
        asking=drawing=false;
        cancelInput();
        saveSketch();
        if(closeAfterAnswer)startClose();
    }
    private void confirmDrawing(GuiGraphicsExtractor g){
        g.nextStratum();
        int cx=folio.w/2,cy=folio.h/2;
        int hover=answerAt(folio.px(g.mouseX()),folio.py(g.mouseY()));
        g.fill(0,0,folio.w,folio.h,0x97091013);
        panel(g,cx-137,cy-50,274,100,false);
        g.centeredText(font,Component.translatable("cartobag.pencil.confirm"),cx,cy-39,GOLD);
        g.centeredText(font,Component.translatable("cartobag.pencil.explain"),cx,cy-21,IVORY);
        g.centeredText(font,Component.translatable("cartobag.pencil.local"),cx,cy-9,MUTED);
        for(int i=0;i<2;i++){
            int x=cx-102+106*i;
            panel(g,x,cy+14,98,23,hover==i);
            var label=Component.translatable("cartobag.pencil."+(i==0?"yes":"no"));
            g.centeredText(font,label,x+49,cy+21,hover==i?GOLD:IVORY);
        }
    }

    private void cancelInput(){
        dragging=pressed=marking=false;
        if(sketch!=null)sketch.end();
    }
    private static Component msg(String key,Object... args){
        return Component.translatable("cartobag.flag."+key,args);
    }
    private void refreshBag(){
        var bag=PaperClient.bag();
        var data=bag.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if(lastData!=data){
            lastData=data;
            if(flagId!=null)pins=Flags.read(bag,dimension);
            meter=BagPatch.ODOMETER.installed(bag)?new MeterView(bag):null;
        }
    }
    private int flagY(){return sketch==null?90:116;}
    private boolean flagAt(double x,double y){
        return flagId!=null && !drawing && x>=8 && x<94 && y>=flagY() && y<flagY()+22;
    }
    private void flagButton(GuiGraphicsExtractor g){
        if(flagId==null || drawing)return;
        int y=flagY();
        panel(g,8,y,86,22,placing || flagAt(mx(g),my(g)));
        g.item(flagIcon,13,y+3);
        g.centeredText(font,placing?Component.translatable("cartobag.pencil.done"):msg("button"),60,y+7,placing?GOLD:IVORY);
    }
    private Flags.Pin pinAt(double x,double y){
        if(drawing || dragging || editor!=null || asking || !onPaper(x,y))return null;
        for(int i=pins.size()-1;i>=0;i--){
            var p=pins.get(i);
            double dx=x-sx(p.x()+0.5),dy=y-sy(p.z()+0.5);
            if(dx>=-2 && dx<10 && dy>=-13 && dy<2)return p;
        }
        return null;
    }
    private void drawPins(GuiGraphicsExtractor g){
        if(pins.isEmpty())return;
        var hovered=pinAt(mx(g),my(g));
        for(var p:pins){
            int x=sx(p.x()+0.5),y=sy(p.z()+0.5);
            if(x<0 || x>=folio.w || y<0 || y>=folio.h-21)continue;
            int outline=p==hovered?IVORY:0xff271d28;
            g.fill(x-1,y-13,x+2,y+1,outline);
            g.fill(x,y-12,x+1,y,GOLD);
            g.fill(x+1,y-12,x+10,y-5,outline);
            g.fill(x+1,y-11,x+9,y-6,COLORS[p.color()].rgb);
            g.fill(x+2,y-11,x+6,y-10,0x66ffffff);
            g.fill(x-1,y-1,x+2,y+1,outline);
            g.fill(x,y-1,x+1,y+1,IVORY);
        }
        if(hovered!=null){
            var title=hovered.name().isEmpty()?msg("pin"):Component.literal(hovered.name());
            g.setTooltipForNextFrame(font,java.util.List.<Component>of(title,
                    Component.literal("X "+hovered.x()+"   Z "+hovered.z()),msg("edit")),
                    java.util.Optional.empty(),g.mouseX(),g.mouseY());
        }
    }
    private final class PinEditor {
        final Flags.Pin pin;
        final boolean existing;
        final EditBox field=new EditBox(font,0,0,238,20,msg("name"));
        int color;
        boolean print,confirmDelete;
        PinEditor(Flags.Pin old){
            existing=old!=null;
            pin=existing?old:new Flags.Pin(downBlockX,downBlockZ,0,"",true);
            color=pin.color();
            print=pin.print();
            field.setMaxLength(Flags.LENGTH);
            field.setHint(msg("name"));
            field.setValue(pin.name());
            field.setFocused(true);
            layout();
        }
        int left(){return folio.w/2-119;}
        int top(){return folio.h/2-72;}
        void layout(){field.setX(left());field.setY(top()+31);}
        int hitTest(double x,double y){
            x-=left();y-=top();
            if(x<0 || x>=238)return -1;
            if(y>=57 && y<77 && x%40<38)return (int)x/40;
            if(y>=82 && y<101)return 6;
            if(y>=112 && y<135 && x%80<78 && (existing || x<160))return 7+(int)x/80;
            return -1;
        }
        void draw(GuiGraphicsExtractor g){
            g.nextStratum();
            int x=left(),y=top(),cx=x+119;
            int hot=hitTest(folio.px(g.mouseX()),folio.py(g.mouseY()));
            g.fill(0,0,folio.w,folio.h,0x99091013);
            panel(g,x-12,y-6,262,152,false);
            g.centeredText(font,existing?msg("modify"):minecraft.player.isCreative()?msg("free"):msg("new",Flags.LEVEL_COST),cx,y+3,GOLD);
            g.centeredText(font,"X "+pin.x()+"   Z "+pin.z(),cx,y+17,MUTED);
            field.extractWidgetRenderState(g);
            for(int i=0;i<COLORS.length;i++){
                int l=x+40*i;
                g.fill(l+2,y+59,l+36,y+75,COLORS[i].rgb);
                g.outline(l,y+57,38,20,color==i?IVORY:hot==i?GOLD:BORDER);
                if(color==i){
                    g.fill(l+16,y+64,l+22,y+70,INK);
                    g.fill(l+17,y+65,l+21,y+69,IVORY);
                }
            }
            g.outline(x+1,y+86,12,12,hot==6?IVORY:GOLD);
            if(print)g.fill(x+4,y+89,x+10,y+95,GOLD);
            g.text(font,msg("print"),x+19,y+88,hot==6?GOLD:IVORY,false);
            for(int i=0;i<(existing?3:2);i++){
                int l=x+80*i;
                panel(g,l,y+112,78,23,hot==7+i);
                g.centeredText(font,msg(i==0?"save":i==1?"cancel":confirmDelete?"sure":"delete"),
                        l+39,y+119,i==2?0xffff9281:i==0?GOLD:IVORY);
            }
        }
        void click(MouseButtonEvent event,boolean twice){
            double x=folio.px(event.x()),y=folio.py(event.y());
            int hit=hitTest(x,y);
            if(hit!=9)confirmDelete=false;
            if(hit==9){
                if(confirmDelete)submit(true);else confirmDelete=true;
            }else if(hit==8)editor=null;
            else if(hit==7)submit(false);
            else if(hit==6)print=!print;
            else if(hit>=0)color=hit;
            else if(x>=left() && x<left()+238 && y>=top()+31 && y<top()+51)
                field.onClick(new MouseButtonEvent(x,y,event.buttonInfo()),twice);
        }
        void submit(boolean remove){
            if(!existing && !minecraft.player.isCreative() && minecraft.player.experienceLevel<Flags.LEVEL_COST){
                editor=null;
                notice(msg("no_level",Flags.LEVEL_COST),0);
                return;
            }
            if(!ClientPlayNetworking.canSend(Flags.Edit.TYPE)){
                editor=null;
                notice(Component.translatable("cartobag.export.offline"),0);
                return;
            }
            String name=field.getValue().replaceAll("[§\\p{Cc}\\p{Cf}]","").strip();
            var updated=new Flags.Pin(pin.x(),pin.z(),color,name,print);
            ClientPlayNetworking.send(new Flags.Edit(flagId,dimension,updated,remove));
            editor=null;
        }
    }
    private boolean pencilAt(double x,double y){
        return sketch!=null && x>=8 && x<94 && y>=90 && y<112;
    }
    private void mark(double x,double y){
        if(!onPaper(x,y)){cancelInput();return;}
        if(tool==ERASER)sketch.erase(xAt(x),zAt(y),scale());
        else if(!sketch.add(xAt(x),zAt(y),scale(),tool)){
            cancelInput();
            notice(Component.translatable("cartobag.pencil.full"),0);
        }
    }
    private void pencilButton(GuiGraphicsExtractor g){
        if(sketch==null)return;
        panel(g,8,90,86,22,drawing || pencilAt(mx(g),my(g)));
        g.item(pencilIcon,13,93);
        var label=Component.translatable("cartobag.pencil."+(drawing?"done":"draw"));
        g.text(font,label,60-font.width(label)/2,97,drawing?GOLD:IVORY,false);
    }
    private void palette(GuiGraphicsExtractor g,int hover){
        int left=tabsLeft();
        for(int i=0;i<=UNDO;i++){
            int x=left+Math.min(i,5)*22+Math.max(0,i-5)*30;
            int w=i<5?22:30;
            if(i==tool || i==hover)g.fill(x+1,9,x+w-1,29,i==tool?GOLD:0xff59422b);
            if(i<5){
                g.fill(x+4,12,x+18,26,0xff0d1016);
                g.fill(x+5,13,x+17,25,Sketch.COLORS[i]);
            }else if(i==ERASER){
                g.pose().pushMatrix();
                g.pose().translate(x+15,19).rotate(-0.7853982f);
                g.fill(-8,-5,8,5,0xff302735);
                g.fill(-7,-4,0,4,0xffff9482);
                g.fill(0,-4,7,4,IVORY);
                g.fill(-7,2,0,4,0xffbb5049);
                g.pose().popMatrix();
            }else{
                g.fill(x+10,15,x+21,17,IVORY);
                g.fill(x+20,15,x+22,24,IVORY);
                g.fill(x+13,22,x+22,24,IVORY);
                for(int j=0;j<5;j++)g.fill(x+7+j,16-j,x+8+j,17+j,IVORY);
            }
        }
        if(hover>=ERASER){
            var tip=Component.translatable("cartobag.pencil."+(hover==ERASER?"erase":"undo"));
            g.setTooltipForNextFrame(font,java.util.List.<Component>of(tip),java.util.Optional.empty(),g.mouseX(),g.mouseY());
        }
    }

    private int tabsLeft() { return Math.max(101,(folio.w-170)/2); }
    private int tabAt(double x,double y) {
        int left=tabsLeft();
        if(y<8 || y>=30 || x<left || x>=left+170) return -1;
        if(drawing)return x<left+110?(int)((x-left)/22):x<left+140?ERASER:UNDO;
        return (int)((x-left)/34);
    }
    private boolean onPaper(double x,double y) {
        if(x<0 || x>=folio.w || y<0 || y>=folio.h-21 || hit(x,y)>=0 || tabAt(x,y)>=0) return false;
        if(meterAt(x,y) || flagAt(x,y) || pencilAt(x,y) || x>=folio.w-34 && y<=50 || x<=94 && y<=86 || x<=86 && y>=folio.h-48) return false;
        return notice==null || System.nanoTime()>=noticeUntil || y<folio.h-79 || y>folio.h-58
                || Math.abs(x-folio.w/2.0)>font.width(notice)/2.0+10;
    }
    private void drawGrid(GuiGraphicsExtractor g) {
        int size=MapExport.span(printScale);
        int step=(int)(size*scale());
        int left=sx(MapExport.origin((int)Math.floor(xAt(0)),printScale));
        int top=sy(MapExport.origin((int)Math.floor(zAt(0)),printScale));
        int mx=mx(g),my=my(g);
        int x0=sx(MapExport.origin((int)Math.floor(xAt(mx)),printScale));
        int z0=sy(MapExport.origin((int)Math.floor(zAt(my)),printScale));
        boolean hover=!drawing && !placing && !dragging && onPaper(mx,my) && pinAt(mx,my)==null;
        if(hover) g.fill(x0,z0,x0+step,z0+step,0x20fff0c6);
        for(int x=left;x<folio.w;x+=step) {
            g.fill(x+1,0,x+2,folio.h-21,0x550c1620);
            g.fill(x,0,x+1,folio.h-21,0xcaffffff);
        }
        for(int y=top;y<folio.h-21;y+=step) {
            g.fill(0,y+1,folio.w,y+2,0x550c1620);
            g.fill(0,y,folio.w,y+1,0xcaffffff);
        }
        if(hover) {
            g.outline(x0,z0,step+1,step+1,0xffffffff);
            g.outline(x0+1,z0+1,step-1,step-1,0xeeffffff);
        }
    }

    private final ItemStack paperIcon=new ItemStack(Items.PAPER);

    private boolean meterAt(double x,double y){
        return meter!=null && x>=folio.w-108 && x<folio.w-8 && y>=54 && y<90;
    }
    private void odometer(GuiGraphicsExtractor g){
        if(meter==null)return;
        int x=folio.w-108;
        boolean hovered=meterAt(mx(g),my(g));
        panel(g,x,54,100,36,hovered);
        g.item(meterIcon,x+6,61);
        g.centeredText(font,Component.translatable("item.cartobag.odometer_patch"),x+60,59,IVORY);
        int width=font.width(meter.number);
        g.pose().pushMatrix();
        float fit=Math.min(1f,70f/Math.max(1,width));
        g.pose().translate(x+60,70).scale(fit);
        g.text(font,meter.number,-width/2,0,meter.color,false);
        g.pose().popMatrix();
        g.fill(x+6,82,x+94,85,0xff3b4645);
        if(meter.fraction>0)g.fill(x+6,82,x+6+Math.max(1,(int)(88*meter.fraction)),85,meter.color);
        if(hovered)g.setTooltipForNextFrame(font,meter.tooltip,java.util.Optional.empty(),g.mouseX(),g.mouseY());
    }
    private void stock(GuiGraphicsExtractor g) {
        int capacity=PaperSupply.capacity(PaperClient.bag());
        int chunks=PaperSupply.availableChunks(PaperClient.bag());
        int sheets=chunks/PaperSupply.CHUNKS, remaining=chunks%PaperSupply.CHUNKS;
        int color=sheets>=PaperSupply.PRINT ? 0xffb7e1a1 : sheets>0 ? GOLD : 0xffff967b;
        panel(g,8,45,86,41,false);
        g.item(paperIcon,13,49);
        String stock=sheets+" / "+capacity;
        g.text(font,stock,59-font.width(stock)/2,53,color,false);
        g.fill(16,66,86,69,0xff3b4645);
        if(sheets>0)g.fill(16,66,16+Math.max(1,70*sheets/capacity),69,color);
        String cost=Component.translatable("cartobag.paper.cost",PaperSupply.PRINT).getString();
        g.text(font,cost,51-font.width(cost)/2,73,sheets<PaperSupply.PRINT?0xffff967b:IVORY,false);
        if(mx(g)>=8 && mx(g)<94 && my(g)>=45 && my(g)<86){
            var lines=java.util.List.<Component>of(
                    Component.translatable("cartobag.paper.stock",sheets,capacity),
                    Component.translatable("cartobag.paper.rate",PaperSupply.CHUNKS),
                    Component.translatable("cartobag.paper.left",remaining),
                    Component.translatable("cartobag.paper.deposit").withStyle(net.minecraft.ChatFormatting.GREEN));
            g.setTooltipForNextFrame(font,lines,java.util.Optional.empty(),g.mouseX(),g.mouseY());
        }
    }

    private void printControls(GuiGraphicsExtractor g) {
        int hover=tabAt(mx(g),my(g));
        int size=MapExport.span(printScale);
        panel(g,8,8,86,33,false);
        g.pose().pushMatrix();
        g.pose().translate(19,18).rotate((float)Math.PI/4);
        g.fill(-5,-5,5,5,GOLD);
        g.fill(-3,-3,3,3,INK);
        g.fill(-1,-1,1,1,IVORY);
        g.pose().popMatrix();
        g.text(font,title,29,14,IVORY,false);
        g.centeredText(font,size+" × "+size,51,27,GOLD);
        panel(g,tabsLeft(),8,170,22,false);
        if(placing)g.centeredText(font,msg("place",pins.size(),Flags.LIMIT),tabsLeft()+85,15,GOLD);
        else if(drawing)palette(g,hover);
        else for(int i=0;i<5;i++){
            int x=tabsLeft()+i*34;
            boolean active=i==printScale;
            if(i>0)g.fill(x,9,x+1,29,0xff655540);
            if(active || i==hover)g.fill(x+1,9,x+34,29,active?GOLD:0xff59422b);
            String label="1:"+(1<<i);
            g.text(font,label,x+17-font.width(label)/2,15,active?INK:IVORY,false);
        }
        if(notice!=null && System.nanoTime()<noticeUntil) {
            int w=font.width(notice)+18;
            panel(g,(folio.w-w)/2,folio.h-79,w,21,false);
            g.text(font,notice,(folio.w-w)/2+9,folio.h-72,noticeColor,false);
        }
    }

    private void marker(GuiGraphicsExtractor g) {
        var p=minecraft.player;
        int x=sx(p.getX()),y=sy(p.getZ());
        if(x<0||x>=folio.w||y<0||y>=folio.h)return;
        var pose=g.pose();
        pose.pushMatrix();
        pose.translate(x,y);
        pose.rotate((float)Math.toRadians(p.getYRot()+180));
        for(int row=-9;row<=6;row++){
            int half=(row+9)*6/15+1;
            g.fill(-half,row,half+1,row+1,0xff251e19);
        }
        for(int row=-7;row<=4;row++){
            int half=(row+7)*5/11;
            g.fill(-half,row,half+1,row+1,IVORY);
            if(row>=-4 && row<=3) {
                int red=(row+4)*3/7;
                g.fill(-red,row,red+1,row+1,0xffd64e37);
            }
        }
        pose.popMatrix();
    }

    private void panel(GuiGraphicsExtractor g,int x,int y,int w,int h,boolean hot) {
        g.fill(x+1,y+2,x+w+1,y+h+2,0x50000000);
        g.fill(x,y,x+w,y+h,hot?0xff59422b:INK);
        g.outline(x,y,w,h,hot?GOLD:BORDER);
    }
    private int hit(double x,double y) {
        if(x<folio.w-31||x>=folio.w-8)return -1;
        int offset=(int)Math.floor(y)-(folio.h-107);
        return offset>=0 && offset<75 && offset%26<23 ? offset/26 : -1;
    }
    private void controls(GuiGraphicsExtractor g) {
        int mx=mx(g), my=my(g), hover=hit(mx,my);
        int mid=folio.w-20;
        for(int i=0;i<3;i++){
            int y=folio.h-107+26*i;
            panel(g,folio.w-31,y,23,23,i==hover);
            if(i<2) {
                g.fill(mid-5,y+11,mid+6,y+13,IVORY);
                if(i==0)g.fill(mid-1,y+6,mid+1,y+17,IVORY);
            }else{
                g.outline(mid-4,y+7,10,10,IVORY);
                g.fill(mid,y+4,mid+2,y+9,GOLD);
                g.fill(mid,y+15,mid+2,y+20,GOLD);
                g.fill(mid-7,y+11,mid-2,y+13,GOLD);
                g.fill(mid+4,y+11,mid+9,y+13,GOLD);
                g.fill(mid,y+11,mid+2,y+13,IVORY);
            }
        }
        if(hover>=0) {
            String text=Component.translatable(drawing && hover==2?"cartobag.pencil.home":"cartobag.button."+hover).getString();
            int tw=font.width(text),ty=folio.h-107+26*hover;
            panel(g,folio.w-40-tw-8,ty+3,tw+10,17,false);
            g.text(font,text,folio.w-43-tw,ty+8,IVORY,false);
        }
    }

    @Override public void extractBackground(GuiGraphicsExtractor g) {}
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        if(minecraft.player==null)return;
        if(following)recenter();
        folio.begin(g,width,height);
        drawPage(g);
        if(asking)confirmDrawing(g);
        if(editor!=null)editor.draw(g);
        folio.end(g,width,height);
    }
    private void drawPage(GuiGraphicsExtractor g){
        drawTerrain(g);
        drawGrid(g);
        if(sketch!=null)sketch.draw(g,xAt(0),zAt(0),scale(),folio.w,folio.h);
        drawPins(g);
        marker(g);
        // North stays up. The two-tone needle doubles as a compass legend.
        int north=folio.w-21;
        panel(g,folio.w-34,8,26,42,false);
        g.centeredText(font,Component.translatable("cartobag.north"),north,13,IVORY);
        for(int i=0;i<10;i++){
            int w=i/2;
            g.fill(north-w,24+i,north+w+1,25+i,0xffef7052);
            g.fill(north-w,43-i,north+w+1,44-i,IVORY);
        }
        g.fill(north-1,32,north+2,36,GOLD);
        printControls(g);
        stock(g);
        odometer(g);
        pencilButton(g);
        flagButton(g);
        // A scale bar in blocks stays useful at any GUI scale.
        int blocks = (int)(64/scale());
        int base = folio.h-33;
        String label = Component.translatable("cartobag.scale",blocks).getString();
        panel(g,8,base-15,78,23,false);
        g.text(font,label,14,base-11,IVORY,false);
        g.fill(14,base+2,79,base+3,GOLD);
        for(int tick=0;tick<=4;tick++){
            int xx=14+tick*16;
            g.fill(xx,base-(tick%2==0?2:0),xx+1,base+3,GOLD);
        }
        controls(g);
        int y=folio.h-21;
        g.fill(0,y,folio.w,folio.h,INK);
        g.fill(0,y,folio.w,y+1,BORDER);
        int mx=mx(g),my=my(g);
        boolean atMap=onPaper(mx,my);
        int x=(int)Math.floor(atMap?xAt(mx):minecraft.player.getX());
        int z=(int)Math.floor(atMap?zAt(my):minecraft.player.getZ());
        String coords="X "+x+"   Z "+z;
        g.text(font,coords,9,y+7,IVORY,false);
        String ratio=zoom>=0?(1<<zoom)+"×":zoom==-1?"½×":"¼×";
        g.text(font,ratio,folio.w-font.width(ratio)-10,y+7,GOLD,false);
        String key=AtlasClient.OPEN.getTranslatedKeyMessage().getString();
        if(AtlasClient.OPEN.isDefault()) key=key.equalsIgnoreCase("Ь") ? "M / Ь" : "M";
        String hint=Component.translatable("cartobag.hint",key).getString();
        if(folio.w<=font.width(coords)+font.width(hint)+64)
            hint=Component.translatable("cartobag.short",key).getString();
        boolean empty=PaperSupply.availableChunks(PaperClient.bag())==0;
        if(drawing){
            hint=Component.translatable("cartobag.pencil."+(tool==ERASER?"rub":"hint")).getString();
            if(folio.w<=font.width(coords)+font.width(hint)+64)
                hint=Component.translatable("cartobag.pencil.short").getString();
        }else if(placing){
            hint=msg("hint").getString();
        }else if(atMap && pinAt(mx,my)!=null){
            hint=msg("edit").getString();
        }else if(empty) {
            hint=Component.translatable("cartobag.paper.empty").getString();
            if(folio.w<=font.width(coords)+font.width(hint)+64)
                hint=Component.translatable("cartobag.paper.short").getString();
        }
        if(folio.w>font.width(coords)+font.width(hint)+64)
            g.text(font,hint,folio.w-46-font.width(hint),y+7,empty?GOLD:MUTED,false);
    }

    private void zoomAt(double x,double y,int delta) {
        double wx=xAt(x),wz=zAt(y);
        int next=Math.clamp(zoom+delta,minZoom(),4);
        if(next==zoom)return;
        folio.nudge(0,delta*0.9f);
        zoom=lastZoom=next;
        if(x!=folio.w/2.0 || y!=folio.h/2.0) following=false;
        centerX+=wx-xAt(x); centerZ+=wz-zAt(y);
        clamp();
    }
    private void clamp() {
        centerX=Math.clamp(centerX,-29999984,29999984);
        centerZ=Math.clamp(centerZ,-29999984,29999984);
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if(closing())return true;
        if(asking || editor!=null)return true;
        cancelInput();
        if(!folio.moving() && dy!=0 && onPaper(folio.px(x),folio.py(y))) zoomAt(folio.px(x),folio.py(y),dy>0?1:-1);
        return true;
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean twice) {
        if(closing())return true;
        if(editor!=null){
            if(event.isLeftMouse())editor.click(event,twice);
            return true;
        }
        if(asking){
            if(event.isLeftMouse())answer(answerAt(folio.px(event.x()),folio.py(event.y())));
            return true;
        }
        if(AtlasClient.OPEN.matchesMouse(event)){onClose();return true;}
        cancelInput();
        if(folio.moving())return true;
        double x=folio.px(event.x()),y=folio.py(event.y());
        if(event.isRightMouse()){
            if(!drawing)recenter();
            else if(onPaper(x,y)){pressed=true;downX=x;downY=y;}
            return true;
        }
        if(!event.isLeftMouse())return false;
        if(flagAt(x,y)){
            notice=null;
            placing=!placing;
            return true;
        }
        if(pencilAt(x,y)){
            placing=false;
            notice=null;
            if(drawing)finishDrawing(false);else drawing=true;
            return true;
        }
        int tab=tabAt(x,y);
        int i=hit(x,y);
        if(tab>=0) {
            if(placing)return true;
            if(drawing){
                if(tab==UNDO)sketch.undo();else tool=tab;
                return true;
            }
            // Keep overview zoom and item scale independent.
            lastPrintScale=printScale=tab;
            notice=null;
        } else if(i==2)recenter();
        else if(i>=0)zoomAt(folio.w/2.0,folio.h/2.0,i==0?1:-1);
        else if(drawing){
            if(onPaper(x,y)){following=false;marking=true;mark(x,y);}
        }
        else if(onPaper(x,y)) {
            pressed=true;
            downX=x; downY=y;
            downBlockX=(int)Math.floor(xAt(x));
            downBlockZ=(int)Math.floor(zAt(y));
        }
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy) {
        if(closing())return true;
        if(asking || editor!=null)return true;
        if(marking && e.isLeftMouse()){mark(folio.px(e.x()),folio.py(e.y()));return true;}
        if(!pressed || !(drawing?e.isRightMouse():e.isLeftMouse()))return false;
        dx/=folio.scale;dy/=folio.scale;
        if(!dragging) {
            dx=folio.px(e.x())-downX; dy=folio.py(e.y())-downY;
            if(dx*dx+dy*dy<9)return true;
            dragging=true;
        }
        following=false;
        folio.nudge(dx/24.0,dy/24.0);
        centerX-=dx/scale();centerZ-=dy/scale();
        clamp();
        return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if(closing())return true;
        if(asking || editor!=null)return true;
        if(drawing){
            if(marking && e.isLeftMouse() && tool!=ERASER)mark(folio.px(e.x()),folio.py(e.y()));
            cancelInput();
            return true;
        }
        if(!e.isLeftMouse())return false;
        boolean click=pressed && !dragging && Math.hypot(folio.px(e.x())-downX,folio.py(e.y())-downY)<3 && onPaper(folio.px(e.x()),folio.py(e.y()));
        cancelInput();
        if(click && flagId!=null){
            var existing=pinAt(downX,downY);
            if(existing!=null || placing){
                if(existing==null && pins.size()>=Flags.LIMIT)notice(msg("full"),0);
                else if(existing==null && !minecraft.level.getWorldBorder().isWithinBounds(downBlockX+0.5,downBlockZ+0.5))
                    notice(msg("border"),0);
                else {
                    notice=null;
                    editor=new PinEditor(existing);
                }
                return true;
            }
        }
        if(click) MapPrinter.print(minecraft,survey,sketch,pencilId,downBlockX,downBlockZ,printScale);
        return true;
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if(closing())return true;
        if(editor!=null){
            if(event.key()==InputConstants.KEY_ESCAPE)editor=null;
            else if(event.key()==InputConstants.KEY_RETURN || event.key()==InputConstants.KEY_NUMPADENTER){
                if(!event.repeat())editor.submit(false);
            }else editor.field.keyPressed(event);
            return true;
        }
        if(asking){
            if(event.key()==InputConstants.KEY_ESCAPE && !event.repeat())asking=false;
            return true;
        }
        if(drawing && event.hasControlDown() && event.key()==InputConstants.KEY_Z){
            cancelInput();
            if(!event.repeat())sketch.undo();
            return true;
        }
        if(AtlasClient.OPEN.matches(event)){
            if(!event.repeat())onClose();
            return true;
        }
        if(event.key()==InputConstants.KEY_HOME){cancelInput();recenter();return true;}
        return super.keyPressed(event);
    }
    @Override public boolean charTyped(CharacterEvent e){
        if(editor==null)return super.charTyped(e);
        editor.field.charTyped(e);
        return true;
    }
    @Override public void removed() {
        for(Sheet s:visible.values()) s.texture.close();
        visible.clear();
        saveSketch();
        survey.save();
        super.removed();
    }
    @Override public boolean isPauseScreen(){return false;}
}
