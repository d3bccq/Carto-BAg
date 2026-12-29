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
import net.minecraft.world.item.Item;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.component.CustomData;

public enum BagPatch {
    NETHER("nether"), END("end"), ODOMETER("odometer");

    private final String id,prefix;
    private final String key;
    private Item item;
    BagPatch(String name){
        id=name+"_patch";
        prefix="cartobag."+name+".";
        key=CartographerBag.ID+":"+id;
    }
    public String translationPrefix(){return prefix;}
    public Item item(){return item;}
    public static BagPatch of(Item item){
        for(var patch:values())if(item==patch.item)return patch;
        return null;
    }

    public boolean installed(ItemStack stack){
        if(stack.getItem()!=CartographerBag.bag)return false;
        var data=stack.get(DataComponents.CUSTOM_DATA);
        return data!=null && data.copyTag().getBooleanOr(key,false);
    }

    public record Install(int slot) implements CustomPacketPayload {
        public static final Type<Install> TYPE=new Type<>(Identifier.fromNamespaceAndPath(CartographerBag.ID,"attach_patch"));
        static final StreamCodec<RegistryFriendlyByteBuf,Install> CODEC=CustomPacketPayload.codec(
                (p,b)->b.writeByte(p.slot),b->new Install(b.readUnsignedByte()));
        public Type<Install> type(){return TYPE;}
    }

    static void init(){
        for(var patch:values()){
            var id=Identifier.fromNamespaceAndPath(CartographerBag.ID,patch.id);
            var itemKey=ResourceKey.create(Registries.ITEM,id);
            patch.item=Registry.register(BuiltInRegistries.ITEM,itemKey,new Item(new Item.Properties().setId(itemKey).stacksTo(1)));
        }
        PayloadTypeRegistry.serverboundPlay().register(Install.TYPE,Install.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Install.TYPE,(p,ctx)->install(ctx.player(),p.slot()));
    }

    private static void install(ServerPlayer player,int slot) {
        if(!player.isAlive() || player.isSpectator() || player.containerMenu!=player.inventoryMenu
                || !player.inventoryMenu.getCarried().isEmpty())return;
        if(slot<0 || (slot>=Inventory.INVENTORY_SIZE && slot!=Inventory.SLOT_OFFHAND))return;
        var bag=BagEquipment.get(player).copy();
        var patch=player.getInventory().getItem(slot);
        // The server determines the patch from the actual inventory slot.
        var kind=of(patch.getItem());
        if(bag.getItem()!=CartographerBag.bag || kind==null || kind.installed(bag))return;
        CustomData.update(DataComponents.CUSTOM_DATA,bag,tag->tag.putBoolean(kind.key,true));
        player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("cartobag.equip.added",patch.getHoverName()));
        patch.shrink(1);
        player.getInventory().setChanged();
        BagEquipment.set(player,bag);
        player.inventoryMenu.broadcastChanges();
    }
}
