package dev.cartobag.client;

import dev.cartobag.Reading;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemStack;
import java.util.HashMap;

public final class Reader {
    public interface State {
        int cartobag$look();
        void cartobag$look(int look);
        BagMotion cartobag$swing();
        void cartobag$swing(BagMotion motion);
        float cartobag$get();
        void cartobag$set(float amount);
    }
    private static final class Motion {
        boolean open;
        float amount;
        long since=System.nanoTime();
        float value(long now){
            float elapsed=(now-since)*1e-9f;
            return Math.clamp(amount+(open?elapsed/FolioView.OPEN:-elapsed/FolioView.CLOSE),0f,1f);
        }
        void target(boolean on){
            if(open==on)return;
            long now=System.nanoTime();
            amount=value(now);
            since=now;
            open=on;
        }
    }
    // The map holds no strong references to unloaded players or worlds.
    private static final java.util.WeakHashMap<Avatar,BagMotion> swings=new java.util.WeakHashMap<>();
    private static final HashMap<Integer,Motion> readers=new HashMap<>();
    private static ClientLevel level;
    private static boolean sent;
    private static int heartbeat;
    public static boolean viewing(){return Minecraft.getInstance().gui.screen() instanceof AtlasScreen;}
    public static float handRetraction(){
        return Minecraft.getInstance().gui.screen() instanceof AtlasScreen screen
                ?ReadingPose.smooth(screen.phase()/0.25f):0;
    }
    public static float cameraDrop(net.minecraft.client.Camera camera){
        Minecraft mc=Minecraft.getInstance();
        if(!(mc.gui.screen() instanceof AtlasScreen screen) || !mc.options.getCameraType().isFirstPerson()
                || camera.entity()!=mc.player || !AtlasClient.wearing(mc))return 0;
        var p=mc.player;
        if(p.isPassenger() || p.isSleeping() || p.isVisuallySwimming() || p.isInWater() || p.isInLava()
                || p.isFallFlying() || !p.onGround())return 0;
        return ReadingPose.drop(1)/16f*ReadingPose.smooth(screen.phase()/0.78f);
    }
    private static void target(int id,boolean open){
        if(open)readers.computeIfAbsent(id,k->new Motion()).target(true);
        else if(readers.containsKey(id))readers.get(id).target(false);
    }
    static void init(){
        ClientPlayNetworking.registerGlobalReceiver(Reading.View.TYPE,(packet,ctx)->{
            world(ctx.client());
            target(packet.id(),packet.reading());
        });
    }
    private static void world(Minecraft client){
        if(level!=client.level){
            readers.clear();swings.clear();sent=false;level=client.level;
        }
    }
    static void tick(Minecraft mc){
        world(mc);
        if(level==null || mc.player==null)return;
        boolean open=mc.gui.screen() instanceof AtlasScreen screen && !screen.closing() && AtlasClient.wearing(mc);
        target(mc.player.getId(),open);
        if(open!=sent || open && --heartbeat<=0){
            sent=open;heartbeat=30;
            if(mc.getConnection()!=null && ClientPlayNetworking.canSend(Reading.Open.TYPE))
                ClientPlayNetworking.send(new Reading.Open(open));
        }
        long now=System.nanoTime();
        readers.entrySet().removeIf(e->(!e.getValue().open && e.getValue().value(now)<=0)
                || (now-e.getValue().since>2_000_000_000L && level.getEntity(e.getKey())==null));
    }
    public static float phase(AvatarRenderState a){return ((State)a).cartobag$get();}
    public static void extract(Avatar player, AvatarRenderState a){
        int look=dev.cartobag.BagEquipment.appearance(player);
        ((State)a).cartobag$look(look);
        boolean wearing=(look & dev.cartobag.BagEquipment.WORN)!=0;
        ((State)a).cartobag$swing(wearing?swings.computeIfAbsent(player,k->new BagMotion()):null);
        if(!wearing)swings.remove(player);
        var motion=readers.get(player.getId());
        float t=motion==null || !player.isAlive() || a.isSpectator || a.isPassenger || a.isFallFlying
                || a.isVisuallySwimming || player.isSleeping() || player.isInWater() || player.isInLava()
                || (!player.onGround() && player.level().noCollision(player,player.getBoundingBox().move(0,-0.06,0)))
                || !wearing
                ?0:motion.value(System.nanoTime());
        ((State)a).cartobag$set(t);
        if(t<=0)return;
        a.leftHandItemState.clear();a.rightHandItemState.clear();a.heldOnHead.clear();
        a.leftHandItemStack=a.rightHandItemStack=ItemStack.EMPTY;
        if(a.nameTagAttachment!=null)
            a.nameTagAttachment=a.nameTagAttachment.add(0,-ReadingPose.drop(t)/16.0,0);
    }
}
