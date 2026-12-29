package dev.cartobag.mixin;

import dev.cartobag.client.PaperClient;
import dev.cartobag.client.BagSlot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.List;

@Mixin(AbstractContainerScreen.class)
abstract class InventoryMixin {
    @Shadow @Final private List<SlotGroup> slotGroups;
    @Shadow protected int leftPos;
    @Shadow protected int topPos;
    @Unique private boolean cartobag$deposit;

    @Inject(method="extractContents",at=@At("TAIL"))
    private void cartobag$cell(GuiGraphicsExtractor g,CallbackInfo ci){
        BagSlot.draw(g,leftPos,topPos);
    }

    @Inject(method="mouseClicked",at=@At("HEAD"),cancellable=true)
    private void cartobag$press(MouseButtonEvent event,boolean twice,CallbackInfoReturnable<Boolean> cir){
        cartobag$deposit=false;
        if(BagSlot.click(leftPos,topPos,event.x(),event.y(),event.isLeftMouse())){
            cartobag$deposit=true;
            cir.setReturnValue(true);
            return;
        }
        if(!event.isLeftMouse())return;
        if(!event.buttonInfo().hasControlDown() || !PaperClient.inInventory())return;
        for(var group:slotGroups)for(var widget:group.children()){
            if(widget.isActive() && widget.isMouseOver(event.x(),event.y()) && PaperClient.useSlot(widget.slot())){
                cartobag$deposit=true;
                cir.setReturnValue(true);
                return;
            }
        }
    }

    @Inject(method="mouseReleased",at=@At("HEAD"),cancellable=true)
    private void cartobag$release(MouseButtonEvent event,CallbackInfoReturnable<Boolean> cir){
        if(cartobag$deposit){
            cartobag$deposit=false;
            cir.setReturnValue(true);
        }
    }
}
