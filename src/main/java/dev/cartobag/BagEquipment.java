package dev.cartobag;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.item.ItemStack;

public final class BagEquipment {
    public static final int REMOVE=-1, CURSOR=-2;
    public static final int WORN=16, FLAG=8, PAPER_SHIFT=5, PAPER_MASK=3, METER_SHIFT=7;

    // The owner gets the real stack. Other players only need the visible upgrades.
    private static final AttachmentType<ItemStack> SLOT=AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath(CartographerBag.ID,"bag_slot"),
            b->b.persistent(ItemStack.CODEC).copyOnDeath()
                    .syncWith(ItemStack.STREAM_CODEC,AttachmentSyncPredicate.targetOnly()));
    private static final AttachmentType<Integer> LOOK=AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath(CartographerBag.ID,"bag_appearance"),
            b->b.copyOnDeath().syncWith(ByteBufCodecs.VAR_INT,AttachmentSyncPredicate.all()));

    public static ItemStack get(Avatar player){
        return ((AttachmentTarget)player).getAttachedOrElse(SLOT,ItemStack.EMPTY);
    }

    public static int appearance(Avatar player){
        return ((AttachmentTarget)player).getAttachedOrElse(LOOK,0);
    }

    private static void refreshAppearance(ServerPlayer player,ItemStack bag){
        var target=(AttachmentTarget)player;
        if(bag.isEmpty()){
            target.removeAttached(LOOK);
            return;
        }
        int bits=WORN | (Pencil.id(bag)!=null?1:0) | (BagPatch.NETHER.installed(bag)?2:0)
                | (BagPatch.END.installed(bag)?4:0) | (Flags.id(bag)!=null?FLAG:0)
                | (PaperSupply.upgrades(bag)<<PAPER_SHIFT);
        // Zero means no dial. Only a tier change needs to reach other players.
        if(BagPatch.ODOMETER.installed(bag))bits|=(1+Odometer.tier(Odometer.count(bag)))<<METER_SHIFT;
        if(bits!=appearance(player))target.setAttached(LOOK,bits);
    }

    // Always publish a new stack after an edit so attachment synchronization sees the change.
    static void set(ServerPlayer player,ItemStack bag){
        var target=(AttachmentTarget)player;
        if(bag.isEmpty())target.removeAttached(SLOT);
        else target.setAttached(SLOT,bag);
        refreshAppearance(player,bag);
    }

    private static void load(ServerPlayer player){
        ItemStack legacy=player.getItemBySlot(EquipmentSlot.CHEST);
        if(legacy.getItem()==CartographerBag.bag && get(player).isEmpty()){
            player.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
            set(player,legacy);
            player.inventoryMenu.broadcastChanges();
        }else refreshAppearance(player,get(player));
    }

    public record Swap(int slot) implements CustomPacketPayload {
        public static final Type<Swap> TYPE=new Type<>(Identifier.fromNamespaceAndPath(CartographerBag.ID,"equip"));
        static final StreamCodec<RegistryFriendlyByteBuf,Swap> CODEC=CustomPacketPayload.codec(
                (p,b)->b.writeByte(p.slot), b->new Swap(b.readByte()));
        public Type<Swap> type(){return TYPE;}
    }

    static void init(){
        ServerPlayerEvents.JOIN.register(BagEquipment::load);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity,source)->{
            if(!(entity instanceof ServerPlayer player) || player.isSpectator()
                    || player.level().getGameRules().get(GameRules.KEEP_INVENTORY))return;
            var bag=get(player);
            if(bag.isEmpty())return;
            set(player,ItemStack.EMPTY);
            if(!EnchantmentHelper.has(bag,EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP))
                player.spawnAtLocation(player.level(),bag);
        });
        PayloadTypeRegistry.serverboundPlay().register(Swap.TYPE,Swap.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Swap.TYPE,(packet,ctx)->swap(ctx.player(),packet.slot()));
    }

    private static void swap(ServerPlayer player,int index){
        if(!player.isAlive() || player.isSpectator() || player.isUsingItem()
                || player.containerMenu!=player.inventoryMenu)return;
        var menu=player.inventoryMenu;
        var inventory=player.getInventory();
        ItemStack old=get(player);
        boolean cursor=index==CURSOR;
        if(!cursor && !menu.getCarried().isEmpty())return;
        ItemStack replacement;
        if(index==REMOVE){
            if(old.isEmpty())return;
            index=inventory.getFreeSlot();
            if(index<0){
                player.sendOverlayMessage(Component.translatable("cartobag.export.full"));
                return;
            }
            replacement=ItemStack.EMPTY;
        }else{
            if(!cursor && (index<0 || (index>=Inventory.INVENTORY_SIZE && index!=Inventory.SLOT_OFFHAND)))return;
            replacement=cursor?menu.getCarried():inventory.getItem(index);
            if(replacement.getItem()!=CartographerBag.bag || replacement.getCount()!=1)return;
        }
        if(cursor)menu.setCarried(old);
        else inventory.setItem(index,old);
        set(player,replacement);
        inventory.setChanged();
        menu.broadcastChanges();
    }
}
