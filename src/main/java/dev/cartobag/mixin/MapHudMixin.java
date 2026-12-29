package dev.cartobag.mixin;
import dev.cartobag.client.Reader;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class MapHudMixin {
    @Inject(method="extractRenderState",at=@At("HEAD"),cancellable=true)
    private void cartobag$hud(CallbackInfo ci){
        if(Reader.viewing())ci.cancel();
    }
}
