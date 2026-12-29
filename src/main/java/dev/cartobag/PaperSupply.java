package dev.cartobag;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/** Keep the original on-disk denomination of 256 units per sheet, including partially used sheets. */
public final class PaperSupply {
    public static final int BASE=64, EXTRA=64, MAX_UPGRADES=3;
    public static final int CHUNKS=128, PRINT=8, BATCH=64;
    private static final int UNITS_PER_SHEET=256, COST=UNITS_PER_SHEET/CHUNKS;
    private static final String KEY="cartobag:paper_units";

    private static final String UPGRADES="cartobag:paper_stacks";

    private static int upgrades(net.minecraft.nbt.CompoundTag tag) {
        return Math.clamp(tag.getIntOr(UPGRADES,0),0,MAX_UPGRADES);
    }
    public static int upgrades(ItemStack bag) {
        var data=bag.get(DataComponents.CUSTOM_DATA);
        return data==null ? 0 : upgrades(data.copyTag());
    }
    public static int capacity(ItemStack bag) { return BASE+EXTRA*upgrades(bag); }

    private static int units(ItemStack bag) {
        var data=bag.get(DataComponents.CUSTOM_DATA);
        if(data==null)return 0;
        var tag=data.copyTag();
        int limit=BASE+EXTRA*upgrades(tag);
        // The last partially used sheet is tracked separately from whole sheets.
        return Math.clamp(tag.getIntOr(KEY,0),0,(limit+1)*UNITS_PER_SHEET-1);
    }
    public static int sheets(ItemStack bag) { return units(bag)/UNITS_PER_SHEET; }
    public static int availableChunks(ItemStack bag){return units(bag)/COST;}

    private static void set(ItemStack bag,int units,int recorded) {
        CustomData.update(DataComponents.CUSTOM_DATA,bag,tag->{
            if(units==0) tag.remove(KEY); else tag.putInt(KEY,units);
            if(recorded>0)Odometer.record(tag,recorded);
        });
    }

    static void payPrint(ItemStack bag) {
        set(bag,units(bag)-PRINT*UNITS_PER_SHEET,0);
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String path) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(CartographerBag.ID,path));
    }
    public record Deposit(int slot) implements CustomPacketPayload {
        public static final Type<Deposit> TYPE=typeOf("deposit");
        static final StreamCodec<RegistryFriendlyByteBuf,Deposit> CODEC=CustomPacketPayload.codec(
                (p,b)->b.writeByte(p.slot), b->new Deposit(b.readUnsignedByte()));
        public Type<Deposit> type(){return TYPE;}
    }
    public record Expand(int slot) implements CustomPacketPayload {
        public static final Type<Expand> TYPE=typeOf("paper_stack");
        static final StreamCodec<RegistryFriendlyByteBuf,Expand> CODEC=CustomPacketPayload.codec(
                (p,b)->b.writeByte(p.slot), b->new Expand(b.readUnsignedByte()));
        public Type<Expand> type(){return TYPE;}
    }
    public record SurveyCost(int ticket,int chunks,int dimension) implements CustomPacketPayload {
        public static final Type<SurveyCost> TYPE=typeOf("survey_dimension");
        static final StreamCodec<RegistryFriendlyByteBuf,SurveyCost> CODEC=CustomPacketPayload.codec(
                (p,b)->{b.writeInt(p.ticket);b.writeByte(p.chunks);b.writeByte(p.dimension);},
                b->new SurveyCost(b.readInt(),b.readUnsignedByte(),b.readUnsignedByte()));
        public Type<SurveyCost> type(){return TYPE;}
    }
    public record SurveyPaid(int ticket,int chunks) implements CustomPacketPayload {
        public static final Type<SurveyPaid> TYPE=typeOf("survey_paid");
        static final StreamCodec<RegistryFriendlyByteBuf,SurveyPaid> CODEC=CustomPacketPayload.codec(
                (p,b)->{b.writeInt(p.ticket);b.writeByte(p.chunks);},
                b->new SurveyPaid(b.readInt(),b.readUnsignedByte()));
        public Type<SurveyPaid> type(){return TYPE;}
    }

    static void init(){
        PayloadTypeRegistry.serverboundPlay().register(Expand.TYPE,Expand.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Deposit.TYPE,Deposit.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(SurveyCost.TYPE,SurveyCost.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SurveyPaid.TYPE,SurveyPaid.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Deposit.TYPE,(p,ctx)->deposit(ctx.player(),p.slot,false));
        ServerPlayNetworking.registerGlobalReceiver(Expand.TYPE,(p,ctx)->deposit(ctx.player(),p.slot,true));
        ServerPlayNetworking.registerGlobalReceiver(SurveyCost.TYPE,(p,ctx)->{
            var player=ctx.player();
            if(!ServerPlayNetworking.canSend(player,SurveyPaid.TYPE))return;
            int paid=p.dimension==CartographerBag.dimensionCode(player.level())?paySurvey(player,p.chunks):0;
            ServerPlayNetworking.send(player,new SurveyPaid(p.ticket,paid));
        });
    }
    private static ItemStack worn(ServerPlayer player){
        var stack=BagEquipment.get(player);
        return player.isAlive() && !player.isSpectator() && stack.getItem()==CartographerBag.bag
                ? stack.copy() : ItemStack.EMPTY;
    }
    private static void sync(ServerPlayer player,ItemStack bag){
        BagEquipment.set(player,bag);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
    }
    private static void deposit(ServerPlayer player,int slot,boolean expand){
        if(player.containerMenu!=player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty())return;
        if(slot<0 || (slot>=Inventory.INVENTORY_SIZE && slot!=Inventory.SLOT_OFFHAND))return;
        var bag=worn(player);
        var stack=player.getInventory().getItem(slot);
        if(bag.isEmpty() || stack.isEmpty())return;
        if(expand){
            int level=upgrades(bag);
            if(stack.getItem()!=CartographerBag.paperStack || level>=MAX_UPGRADES)return;
            CustomData.update(DataComponents.CUSTOM_DATA,bag,tag->tag.putInt(UPGRADES,level+1));
            stack.shrink(1);
            player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("cartobag.equip.capacity",capacity(bag)));
        }else{
            if(stack.getItem()!=Items.PAPER)return;
            int amount=Math.min(capacity(bag)-sheets(bag),stack.getCount());
            if(amount<=0)return;
            stack.shrink(amount);
            set(bag,units(bag)+amount*UNITS_PER_SHEET,0);
            player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("cartobag.paper.stock",sheets(bag),capacity(bag)));
        }
        sync(player,bag);
    }
    private static int paySurvey(ServerPlayer player,int count){
        if(count<1 || count>BATCH)return 0;
        var bag=worn(player);
        if(!CartographerBag.canMap(player.level(),bag))return 0;
        int available=units(bag), paid=Math.min(count,available/COST);
        if(paid>0){
            set(bag,available-paid*COST,paid);
            sync(player,bag);
        }
        return paid;
    }
}
