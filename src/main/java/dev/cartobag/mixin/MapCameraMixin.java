package dev.cartobag.mixin;

import dev.cartobag.client.Reader;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Camera.class)
abstract class MapCameraMixin {
    // Offset the freshly interpolated eye position, never the player or the previous frame.
    @ModifyArg(method="alignWithEntity",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/Camera;setPosition(DDD)V"),index=1)
    private double cartobag$seatedEye(double y){
        return y-Reader.cameraDrop((Camera)(Object)this);
    }
}
