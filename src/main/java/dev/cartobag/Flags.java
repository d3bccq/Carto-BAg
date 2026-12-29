package dev.cartobag;

import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.saveddata.maps.MapBanner;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.item.component.CustomData;

public final class Flags {
    private static final String KEY="cartobag:flag";

    // Reject delayed edits after the wearer swaps bags.
    public static UUID id(ItemStack bag) {
        if (bag.getItem()!=CartographerBag.bag) return null;
        var data=bag.get(DataComponents.CUSTOM_DATA);
        if(data==null)return null;
        String value=data.copyTag().getStringOr(KEY,"");
        if(value.length()!=36)return null;
        try {return UUID.fromString(value);}
        catch(IllegalArgumentException invalid){return null;}
    }

    public record Install(int slot) implements CustomPacketPayload {
        public static final Type<Install> TYPE=new Type<>(Identifier.fromNamespaceAndPath(CartographerBag.ID,"flag"));
        static final StreamCodec<RegistryFriendlyByteBuf,Install> CODEC=CustomPacketPayload.codec(
                (p,b)->b.writeByte(p.slot),b->new Install(b.readUnsignedByte()));
        public Type<Install> type(){return TYPE;}
    }

    public static final int LIMIT=64, LENGTH=24, LEVEL_COST=1;
    public enum Color {
        RED(DyeColor.RED,0xffed5753), ORANGE(DyeColor.ORANGE,0xffff993d),
        YELLOW(DyeColor.YELLOW,0xffffda52), GREEN(DyeColor.LIME,0xff94d856),
        BLUE(DyeColor.LIGHT_BLUE,0xff5bc9fa), PURPLE(DyeColor.PURPLE,0xffbb82ee);
        final DyeColor dye;
        public final int rgb;
        Color(DyeColor dye,int rgb){this.dye=dye;this.rgb=rgb;}
    }
    public record Pin(int x,int z,int color,String name,boolean print) {
        boolean valid(){
            return x>=-30000000 && x<30000000 && z>=-30000000 && z<30000000
                    && color>=0 && color<Color.values().length && name.length()<=LENGTH
                    && name.codePoints().noneMatch(c->c==167 || Character.isISOControl(c) || Character.getType(c)==Character.FORMAT);
        }
        MapBanner banner(){
            var label=name.isBlank()?java.util.Optional.<Component>empty():java.util.Optional.<Component>of(Component.literal(name));
            return new MapBanner(new BlockPos(x,0,z),Color.values()[color].dye,label);
        }
        CompoundTag save(){
            var tag=new CompoundTag();
            tag.putInt("x",x);tag.putInt("z",z);tag.putInt("color",color);
            tag.putString("name",name);tag.putBoolean("print",print);
            return tag;
        }
    }
    private static String key(int dimension){return "cartobag:pins_"+dimension;}
    public static List<Pin> read(ItemStack bag,int dimension){
        var pins=new ArrayList<Pin>();
        var data=bag.get(DataComponents.CUSTOM_DATA);
        if(data==null || id(bag)==null)return pins;
        var list=data.copyTag().getListOrEmpty(key(dimension));
        for(int i=0;i<Math.min(LIMIT,list.size());i++){
            var t=list.getCompoundOrEmpty(i);
            var p=new Pin(t.getIntOr("x",0),t.getIntOr("z",0),t.getIntOr("color",-1),
                    t.getStringOr("name",""),t.getBooleanOr("print",false));
            if(p.valid())pins.add(p);
        }
        return pins;
    }
    public record Edit(UUID bagId,int dimension,Pin pin,boolean remove) implements CustomPacketPayload {
        public static final Type<Edit> TYPE=new Type<>(Identifier.fromNamespaceAndPath(CartographerBag.ID,"pin_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf,Edit> CODEC=CustomPacketPayload.codec(
            (p,b)->{
                b.writeUUID(p.bagId);b.writeByte(p.dimension);
                b.writeInt(p.pin.x);b.writeInt(p.pin.z);b.writeByte(p.pin.color);
                b.writeUtf(p.pin.name,LENGTH);b.writeBoolean(p.pin.print);b.writeBoolean(p.remove);
            }, b->new Edit(b.readUUID(),b.readUnsignedByte(),
                    new Pin(b.readInt(),b.readInt(),b.readUnsignedByte(),b.readUtf(LENGTH),b.readBoolean()),b.readBoolean()));
        public Type<Edit> type(){return TYPE;}
    }
    private static void edit(ServerPlayer player,Edit request){
        var bag=BagEquipment.get(player).copy();
        Pin pin=request.pin;
        if(!player.isAlive() || player.isSpectator() || player.containerMenu!=player.inventoryMenu
                || !request.bagId.equals(id(bag)) || !CartographerBag.canMap(player.level(),bag)
                || request.dimension!=CartographerBag.dimensionCode(player.level()) || !pin.valid())return;
        var pins=read(bag,request.dimension);
        boolean found=pins.removeIf(p->p.x==pin.x && p.z==pin.z);
        if(request.remove && !found)return;
        boolean charge=!found && !request.remove && !player.isCreative();
        if(!request.remove){
            if(pins.size()>=LIMIT || (!found && !player.level().getWorldBorder().isWithinBounds(pin.x+0.5,pin.z+0.5)))return;
            if(charge && player.experienceLevel<LEVEL_COST){
                player.sendOverlayMessage(Component.translatable("cartobag.flag.no_level",LEVEL_COST));
                return;
            }
            pins.add(pin);
        }
        var list=new ListTag();
        for(var p:pins)list.add(p.save());
        CustomData.update(DataComponents.CUSTOM_DATA,bag,tag->tag.put(key(request.dimension),list));
        if(charge)player.giveExperienceLevels(-LEVEL_COST);
        player.getInventory().setChanged();
        BagEquipment.set(player,bag);
        player.inventoryMenu.broadcastChanges();
    }

    static void init(){
        PayloadTypeRegistry.serverboundPlay().register(Edit.TYPE,Edit.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Edit.TYPE,(p,ctx)->edit(ctx.player(),p));
        PayloadTypeRegistry.serverboundPlay().register(Install.TYPE,Install.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Install.TYPE,(p,ctx)->install(ctx.player(),p.slot()));
    }

    private static void install(ServerPlayer player,int slot) {
        if(!player.isAlive() || player.isSpectator() || player.containerMenu!=player.inventoryMenu
                || !player.inventoryMenu.getCarried().isEmpty())return;
        if(slot<0 || (slot>=Inventory.INVENTORY_SIZE && slot!=Inventory.SLOT_OFFHAND))return;
        var bag=BagEquipment.get(player).copy();
        var flag=player.getInventory().getItem(slot);
        if(bag.getItem()!=CartographerBag.bag || id(bag)!=null || flag.getItem()!=CartographerBag.flag)return;
        CustomData.update(DataComponents.CUSTOM_DATA,bag,tag->tag.putString(KEY,UUID.randomUUID().toString()));
        player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("cartobag.equip.added",flag.getHoverName()));
        flag.shrink(1);
        player.getInventory().setChanged();
        BagEquipment.set(player,bag);
        player.inventoryMenu.broadcastChanges();
    }
}
