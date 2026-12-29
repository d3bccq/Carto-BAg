package dev.cartobag.mixin;
import dev.cartobag.client.ReadingPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=HumanoidModel.class,priority=700)
abstract class ReaderModelMixin {
    @Inject(method="setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V",at=@At("RETURN"))
    private void cartobag$pose(HumanoidRenderState state,CallbackInfo ci){
        if(state instanceof AvatarRenderState a) ReadingPose.animate((HumanoidModel<?>)(Object)this,a);
    }
}
