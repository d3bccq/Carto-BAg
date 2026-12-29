package dev.cartobag;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import java.util.WeakHashMap;

/** Ephemeral animation state only. Never set a passenger, a pose or a collision box. */
public final class Reading {
    public record Open(boolean value) implements CustomPacketPayload {
        public static final Type<Open> TYPE=new Type<>(Identifier.fromNamespaceAndPath("cartobag","reading"));
        static final StreamCodec<RegistryFriendlyByteBuf,Open> CODEC=CustomPacketPayload.codec(
                (p,b)->b.writeBoolean(p.value),b->new Open(b.readBoolean()));
        public Type<Open> type(){return TYPE;}
    }
    public record View(int id,boolean reading) implements CustomPacketPayload {
        public static final Type<View> TYPE=new Type<>(Identifier.fromNamespaceAndPath("cartobag","reader"));
        static final StreamCodec<RegistryFriendlyByteBuf,View> CODEC=CustomPacketPayload.codec(
                (p,b)->{b.writeVarInt(p.id);b.writeBoolean(p.reading);},
                b->new View(b.readVarInt(),b.readBoolean()));
        public Type<View> type(){return TYPE;}
    }
    private static final WeakHashMap<ServerPlayer,Integer> active=new WeakHashMap<>();
    private static boolean ready(ServerPlayer p){
        return p.isAlive() && !p.isRemoved() && !p.isSpectator() && !p.isSleeping()
                && CartographerBag.canMap(p.level(),BagEquipment.get(p));
    }
    private static void send(ServerPlayer observer,View view){
        if(ServerPlayNetworking.canSend(observer,View.TYPE)) ServerPlayNetworking.send(observer,view);
    }
    private static void publish(ServerPlayer p,boolean on){
        var view=new View(p.getId(),on);
        for(var observer:PlayerLookup.tracking(p))send(observer,view);
    }
    static void init(){
        PayloadTypeRegistry.serverboundPlay().register(Open.TYPE,Open.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(View.TYPE,View.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Open.TYPE,(packet,ctx)->{
            ServerPlayer p=ctx.player();
            if(packet.value && ready(p)){
                if(active.put(p,ctx.server().getTickCount())==null)publish(p,true);
            }else if(active.remove(p)!=null)publish(p,false);
        });
        EntityTrackingEvents.START_TRACKING.register((entity,observer)->{
            if(entity instanceof ServerPlayer reader && active.containsKey(reader))
                send(observer,new View(reader.getId(),true));
        });
        EntityTrackingEvents.STOP_TRACKING.register((entity,observer)->{
            if(entity instanceof ServerPlayer reader && active.containsKey(reader))
                send(observer,new View(reader.getId(),false));
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->active.remove(handler.player));
        ServerTickEvents.END_SERVER_TICK.register(server->{
            var entries=active.entrySet().iterator();
            while(entries.hasNext()){
                var e=entries.next();
                var p=e.getKey();
                if(p==null || !ready(p) || server.getTickCount()-e.getValue()>100){
                    entries.remove();
                    if(p!=null && !p.isRemoved())publish(p,false);
                }
            }
        });
    }
}
