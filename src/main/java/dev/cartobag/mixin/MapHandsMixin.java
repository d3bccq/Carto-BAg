package dev.cartobag.mixin;

import dev.cartobag.client.Reader;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class MapHandsMixin {
    @Inject(method="submitHandsWithItems",at=@At("HEAD"),cancellable=true)
    private void cartobag$hands(float delta,com.mojang.blaze3d.vertex.PoseStack pose,
            net.minecraft.client.renderer.SubmitNodeCollector nodes,
            net.minecraft.client.renderer.state.level.PlayerRenderState player,
            net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState items,CallbackInfo ci){
        // GameRenderer supplies a fresh stack dedicated to this hand pass.
        float down=Reader.handRetraction();
        if(down>=1)ci.cancel();
        else if(down>0)pose.translate(0,-1.35f*down,0);
    }
}
