package dev.cartobag;

import java.util.UUID;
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

public final class Pencil {
    private static final String KEY="cartobag:pencil";

    // A stable ID separates local drawings even for two upgraded bags in the same world.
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
        public static final Type<Install> TYPE=new Type<>(Identifier.fromNamespaceAndPath(CartographerBag.ID,"pencil"));
        static final StreamCodec<RegistryFriendlyByteBuf,Install> CODEC=CustomPacketPayload.codec(
                (p,b)->b.writeByte(p.slot),b->new Install(b.readUnsignedByte()));
        public Type<Install> type(){return TYPE;}
    }

    static void init(){
        PayloadTypeRegistry.serverboundPlay().register(Install.TYPE,Install.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Install.TYPE,(p,ctx)->install(ctx.player(),p.slot()));
    }

    private static void install(ServerPlayer player,int slot) {
        if(!player.isAlive() || player.isSpectator() || player.containerMenu!=player.inventoryMenu
                || !player.inventoryMenu.getCarried().isEmpty())return;
        if(slot<0 || (slot>=Inventory.INVENTORY_SIZE && slot!=Inventory.SLOT_OFFHAND))return;
        var bag=BagEquipment.get(player).copy();
        var pencil=player.getInventory().getItem(slot);
        if(bag.getItem()!=CartographerBag.bag || id(bag)!=null || pencil.getItem()!=CartographerBag.pencil)return;
        CustomData.update(DataComponents.CUSTOM_DATA,bag,tag->tag.putString(KEY,UUID.randomUUID().toString()));
        player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("cartobag.equip.added",pencil.getHoverName()));
        pencil.shrink(1);
        player.getInventory().setChanged();
        BagEquipment.set(player,bag);
        player.inventoryMenu.broadcastChanges();
    }
}
