package dev.cartobag.mixin;
import dev.cartobag.client.Reader;
import dev.cartobag.client.BagMotion;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AvatarRenderState.class)
abstract class ReaderStateMixin implements Reader.State {
    @Unique private int cartobag$appearance;
    public int cartobag$look(){return cartobag$appearance;}
    public void cartobag$look(int look){cartobag$appearance=look;}
    @Unique private BagMotion cartobag$motion;
    public BagMotion cartobag$swing(){return cartobag$motion;}
    public void cartobag$swing(BagMotion motion){cartobag$motion=motion;}
    @Unique private float cartobag$reading;
    public float cartobag$get(){return cartobag$reading;}
    public void cartobag$set(float value){cartobag$reading=value;}
}
