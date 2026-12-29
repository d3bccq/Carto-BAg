package dev.cartobag.client;

import dev.cartobag.CartographerBag;
import dev.cartobag.BagEquipment;
import dev.cartobag.Pencil;
import dev.cartobag.Flags;
import dev.cartobag.BagPatch;
import dev.cartobag.PaperSupply;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class PaperClient {
    static ItemStack bag(){
        var p=Minecraft.getInstance().player;
        return p==null ? ItemStack.EMPTY : BagEquipment.get(p);
    }
    static boolean inventoryOpen(){
        var mc=Minecraft.getInstance();
        var screen=mc.gui.screen();
        return (screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen creative
                && creative.isInventoryOpen()) && mc.player!=null && mc.player.isAlive() && !mc.player.isSpectator();
    }
    public static boolean inInventory(){
        return inventoryOpen() && Minecraft.getInstance().player.containerMenu.getCarried().isEmpty();
    }
    static void slotClick(){
        var mc=Minecraft.getInstance();
        var carried=mc.player.containerMenu.getCarried();
        if(!carried.isEmpty()){
            // Creative cursor contents belong to the client's item picker, never trust them on the server.
            if(carried.getItem()!=CartographerBag.bag)return;
            if(mc.gui.screen() instanceof CreativeModeInventoryScreen)notifyPlayer("cartobag.slot.creative");
            else send(new BagEquipment.Swap(BagEquipment.CURSOR));
        }else if(!bag().isEmpty()){
            if(mc.player.getInventory().getFreeSlot()<0)notifyPlayer("cartobag.export.full");
            else send(new BagEquipment.Swap(BagEquipment.REMOVE));
        }else notifyPlayer("cartobag.equip.put");
    }
    // Creative inventory wraps slots and renumbers them. Resolve the real player's stack.
    private static int source(ItemStack stack){
        var inv=Minecraft.getInstance().player.getInventory();
        for(int i=0;i<Inventory.INVENTORY_SIZE;i++) if(inv.getItem(i)==stack)return i;
        return inv.getItem(Inventory.SLOT_OFFHAND)==stack ? Inventory.SLOT_OFFHAND : -1;
    }
    public static boolean handled(ItemStack stack){
        var item=stack.getItem();
        return item==CartographerBag.bag || item==CartographerBag.flag || item==CartographerBag.pencil || item==CartographerBag.paperStack
                || BagPatch.of(item)!=null || item==Items.PAPER && AtlasClient.wearing(Minecraft.getInstance());
    }
    public static boolean useSlot(Slot slot){
        var stack=slot.getItem();
        if(!handled(stack))return false;
        var player=Minecraft.getInstance().player;
        if(slot.container!=player.getInventory() || !slot.mayPickup(player))return false;
        int index=source(stack);
        return index>=0 && use(stack,index);
    }
    private static boolean notifyPlayer(String key){
        Minecraft.getInstance().gui.hud.setOverlayMessage(Component.translatable(key),false);
        return true;
    }
    private static boolean send(net.minecraft.network.protocol.common.custom.CustomPacketPayload packet){
        if(!ClientPlayNetworking.canSend(packet.type()))return notifyPlayer("cartobag.export.offline");
        ClientPlayNetworking.send(packet);
        return true;
    }
    // Hand and inventory shortcuts resolve to precisely the same server actions.
    public static boolean use(ItemStack stack,int index){
        if(!handled(stack))return false;
        var item=stack.getItem();
        if(item==CartographerBag.bag)return send(new BagEquipment.Swap(index));
        if(!AtlasClient.wearing(Minecraft.getInstance()))return notifyPlayer("cartobag.not_equipped");
        var current=bag();
        if(item==CartographerBag.paperStack){
            if(PaperSupply.upgrades(current)>=PaperSupply.MAX_UPGRADES)return notifyPlayer("cartobag.stack.full");
            return send(new PaperSupply.Expand(index));
        }
        var patch=BagPatch.of(item);
        if(patch!=null){
            if(patch.installed(current))return notifyPlayer(patch.translationPrefix()+"already");
            return send(new BagPatch.Install(index));
        }
        if(item==CartographerBag.flag){
            if(Flags.id(current)!=null)return notifyPlayer("cartobag.flag.already");
            return send(new Flags.Install(index));
        }
        if(item==CartographerBag.pencil){
            if(Pencil.id(current)!=null)return notifyPlayer("cartobag.pencil.already");
            return send(new Pencil.Install(index));
        }
        if(PaperSupply.sheets(current)>=PaperSupply.capacity(current))return notifyPlayer("cartobag.paper.full");
        return send(new PaperSupply.Deposit(index));
    }
    static void init(){
        ClientPlayNetworking.registerGlobalReceiver(PaperSupply.SurveyPaid.TYPE,(p,ctx)->Survey.paid(p));
        ItemTooltipCallback.EVENT.register((stack,context,flags,lines)->{
            var patch=BagPatch.of(stack.getItem());
            if(!handled(stack))return;
            boolean own=inInventory() && source(stack)>=0;
            boolean usable=false;
            boolean wearing=AtlasClient.wearing(Minecraft.getInstance());
            if(stack.getItem()==CartographerBag.bag){
                lines.add(Component.translatable("cartobag.paper.stock",PaperSupply.sheets(stack),PaperSupply.capacity(stack))
                        .withStyle(ChatFormatting.GOLD));
                if(stack==bag() && inInventory()){
                    boolean full=Minecraft.getInstance().player.getInventory().getFreeSlot()<0;
                    lines.add(Component.translatable(full?"cartobag.export.full":"cartobag.equip.remove")
                            .withStyle(full?ChatFormatting.YELLOW:ChatFormatting.GREEN));
                    lines.add(Component.translatable("cartobag.equip.open",AtlasClient.OPEN.getTranslatedKeyMessage())
                            .withStyle(ChatFormatting.AQUA));
                }else{
                    lines.add(Component.translatable(own?"cartobag.equip.put":"cartobag.equip.hand")
                            .withStyle(ChatFormatting.GREEN));
                    usable=true;
                }
                int level=PaperSupply.upgrades(stack);
                if(level>0)lines.add(Component.translatable("cartobag.stack.level",level,PaperSupply.MAX_UPGRADES)
                        .withStyle(ChatFormatting.GRAY));
                if(Flags.id(stack)!=null)lines.add(Component.translatable("item.cartobag.cartographer_flag")
                        .withStyle(ChatFormatting.RED));
                if(Pencil.id(stack)!=null)lines.add(Component.translatable("cartobag.pencil.installed")
                        .withStyle(ChatFormatting.AQUA));
                if(BagPatch.ODOMETER.installed(stack))MeterView.addTooltip(lines,stack);
                if(BagPatch.NETHER.installed(stack))lines.add(Component.translatable("item.cartobag.nether_patch")
                        .withStyle(ChatFormatting.GOLD));
                if(BagPatch.END.installed(stack))lines.add(Component.translatable("item.cartobag.end_patch")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            }else if(stack.getItem()==CartographerBag.paperStack){
                var current=bag();
                boolean maxed=wearing && PaperSupply.upgrades(current)>=PaperSupply.MAX_UPGRADES;
                lines.add(Component.translatable("cartobag.stack.effect",PaperSupply.EXTRA,PaperSupply.MAX_UPGRADES)
                        .withStyle(ChatFormatting.GRAY));
                if(wearing && !maxed){
                    int limit=PaperSupply.capacity(current);
                    lines.add(Component.translatable("cartobag.stack.next",limit,limit+PaperSupply.EXTRA)
                            .withStyle(ChatFormatting.GOLD));
                }
                usable=wearing && !maxed;
                String action=maxed?"full":!wearing?"wear":own?"install":"inventory";
                lines.add(Component.translatable("cartobag.stack."+action)
                        .withStyle(maxed?ChatFormatting.YELLOW:ChatFormatting.GREEN));
            }else if(patch!=null){
                boolean installed=patch.installed(bag());
                String prefix=patch.translationPrefix();
                usable=wearing && !installed;
                String action=installed?"already":!wearing?"wear"
                        :own?"attach":"inventory";
                lines.add(Component.translatable(prefix+"effect").withStyle(ChatFormatting.GRAY));
                lines.add(Component.translatable(prefix+action)
                        .withStyle(installed?ChatFormatting.YELLOW:ChatFormatting.GREEN));
            }else if(stack.getItem()==CartographerBag.pencil || stack.getItem()==CartographerBag.flag){
                boolean flag=stack.getItem()==CartographerBag.flag;
                if(flag)lines.add(Component.translatable("cartobag.flag.info").withStyle(ChatFormatting.GRAY));
                boolean installed=flag?Flags.id(bag())!=null:Pencil.id(bag())!=null;
                usable=wearing && !installed;
                String action=installed?"already":!wearing?"wear":own?"attach":"inventory";
                lines.add(Component.translatable((flag?"cartobag.flag.":"cartobag.pencil.")+action)
                        .withStyle(installed?ChatFormatting.YELLOW:ChatFormatting.GREEN));
            }else if(stack.getItem()==Items.PAPER && wearing && own){
                int n=PaperSupply.sheets(bag());
                boolean full=n>=PaperSupply.capacity(bag());
                usable=!full;
                lines.add(Component.translatable(full?"cartobag.paper.full":"cartobag.paper.deposit")
                        .withStyle(full?ChatFormatting.YELLOW:ChatFormatting.GREEN));
                lines.add(Component.translatable("cartobag.paper.stock",n,PaperSupply.capacity(bag()))
                        .withStyle(ChatFormatting.GRAY));
            }
            if(own && usable)
                lines.add(Component.translatable("cartobag.equip.air").withStyle(ChatFormatting.DARK_GRAY));
        });
    }
}
