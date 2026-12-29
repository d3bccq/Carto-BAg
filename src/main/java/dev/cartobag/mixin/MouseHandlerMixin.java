package dev.cartobag.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.cartobag.client.PaperClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void cartobag$use(long window, MouseButtonInfo click, int action, CallbackInfo ci) {
        if (action != InputConstants.PRESS || !click.isRightMouse()) return;
        var client = Minecraft.getInstance();
        var player = client.player;
        if (window != client.getWindow().handle() || !client.isWindowActive()
                || client.gui.screen() != null || client.gui.overlay() != null
                || !client.mouseHandler.isMouseGrabbed() || client.gameMode == null
                || player == null || !player.isAlive() || player.isSpectator()
                || player.containerMenu != player.inventoryMenu || player.isUsingItem()
                || !player.inventoryMenu.getCarried().isEmpty()) return;

        // Leave block and entity interactions alone. Ctrl retains the old explicit shortcut.
        if(!click.hasControlDown() && (client.hitResult==null || client.hitResult.getType()!=HitResult.Type.MISS))return;
        var hand=player.getMainHandItem();
        int index=player.getInventory().getSelectedSlot();
        if(hand.isEmpty() || click.hasControlDown() && !PaperClient.handled(hand)){
            hand=player.getOffhandItem();
            index=Inventory.SLOT_OFFHAND;
        }
        if(PaperClient.use(hand,index))ci.cancel();
    }
}
