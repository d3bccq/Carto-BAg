package dev.cartobag;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.material.MapColor;
import java.util.WeakHashMap;

/** The server generates the actual vanilla stack, map id and coordinates. No client NBT. */
public final class MapExport {
    public static final int PIXELS = 128 * 128;
    public static final int OK=0, FULL=1, EMPTY=2, INVALID=3, WAIT=4, NO_PAPER=7;
    private static final WeakHashMap<ServerPlayer,Integer> LAST = new WeakHashMap<>();

    public static int span(int scale) { return 128 << scale; }
    public static int origin(int block, int scale) {
        int size = span(scale);
        return Math.floorDiv(block+64,size)*size-64;
    }

    public record Request(int x, int z, int scale, byte[] colors, java.util.UUID pencilId, int dimension) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(
                Identifier.fromNamespaceAndPath(CartographerBag.ID,"export_dimension"));
        static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC =
                CustomPacketPayload.codec(Request::write, Request::read);
        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeInt(x); buf.writeInt(z); buf.writeByte(scale); buf.writeByteArray(colors);
            buf.writeBoolean(pencilId!=null);
            if(pencilId!=null)buf.writeUUID(pencilId);
            buf.writeByte(dimension);
        }
        private static Request read(RegistryFriendlyByteBuf buf) {
            return new Request(buf.readInt(),buf.readInt(),buf.readUnsignedByte(),buf.readByteArray(PIXELS),
                    buf.readBoolean()?buf.readUUID():null,buf.readUnsignedByte());
        }
        @Override public Type<Request> type() { return TYPE; }
    }

    public record Result(int status, int scale) implements CustomPacketPayload {
        public static final Type<Result> TYPE = new Type<>(
                Identifier.fromNamespaceAndPath(CartographerBag.ID,"export_result"));
        static final StreamCodec<RegistryFriendlyByteBuf,Result> CODEC =
                CustomPacketPayload.codec(Result::write, Result::read);
        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(status); buf.writeByte(scale);
        }
        private static Result read(RegistryFriendlyByteBuf buf) {
            return new Result(buf.readUnsignedByte(),buf.readUnsignedByte());
        }
        @Override public Type<Result> type() { return TYPE; }
    }

    public static void init() {
        PayloadTypeRegistry.serverboundPlay().register(Request.TYPE,Request.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Result.TYPE,Result.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Request.TYPE,(request,context) -> {
            var player=context.player();
            if (!ServerPlayNetworking.canSend(player,Result.TYPE)) return;
            int status=give(player,request,context.server().getTickCount());
            ServerPlayNetworking.send(player,new Result(status,Math.clamp(request.scale(),0,4)));
        });
    }

    private static int give(ServerPlayer player, Request r, int now) {
        if (!player.isAlive() || player.isSpectator() || r.dimension!=CartographerBag.dimensionCode(player.level())
                || !CartographerBag.canMap(player.level(),BagEquipment.get(player))
                || r.scale<0 || r.scale>4 || r.colors.length!=PIXELS
                || r.x < -30000000 || r.x >= 30000000 || r.z < -30000000 || r.z >= 30000000
                || !player.level().getWorldBorder().isWithinBounds(r.x+0.5,r.z+0.5)) return INVALID;
        Integer last=LAST.get(player);
        if (last!=null && now-last<5) return WAIT;
        if (player.getInventory().getFreeSlot()<0) return FULL;
        boolean known=false;
        for (byte value : r.colors) {
            if(value==0) continue;
            if(MapColor.byId((value&255)>>>2)==MapColor.NONE) return INVALID;
            known=true;
        }
        if(!known) return EMPTY;
        var bag=BagEquipment.get(player).copy();
        if(r.pencilId!=null && !r.pencilId.equals(Pencil.id(bag)))return INVALID;
        if(PaperSupply.sheets(bag)<PaperSupply.PRINT) return NO_PAPER;
        LAST.put(player,now);
        var stack=MapItem.create(player.level(),r.x,r.z,(byte)r.scale,true,false);
        var data=MapItem.getSavedData(stack,player.level());
        if(data==null) return INVALID;
        var banners=Flags.read(bag,r.dimension).stream().filter(p->p.print()
                && origin(p.x(),r.scale)==origin(r.x,r.scale)
                && origin(p.z(),r.scale)==origin(r.z,r.scale)).map(Flags.Pin::banner).toList();
        // A locked snapshot keeps virtual banners from being removed by terrain updates.
        if(!banners.isEmpty()){
            data=dev.cartobag.mixin.MapSnapshot.cartobag$create(data.dimension,data.centerX,data.centerZ,
                    data.scale,java.nio.ByteBuffer.wrap(r.colors),true,false,true,banners,java.util.List.of());
        }else{
            System.arraycopy(r.colors,0,data.colors,0,PIXELS);
            if(r.dimension==CartographerBag.NETHER || r.pencilId!=null)data=data.locked();
        }
        if(data.locked)player.level().setMapData(stack.get(net.minecraft.core.component.DataComponents.MAP_ID),data);
        data.setDirty();
        if(!player.getInventory().add(stack)) return FULL;
        PaperSupply.payPrint(bag);
        BagEquipment.set(player,bag);
        player.inventoryMenu.broadcastChanges();
        return OK;
    }
}
