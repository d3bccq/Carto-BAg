package dev.cartobag.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import java.nio.ByteBuffer;
import java.util.List;

@Mixin(MapItemSavedData.class)
public interface MapSnapshot {
    // Use the same constructor as vanilla map loading to populate both banners and decorations.
    @Invoker("<init>")
    static MapItemSavedData cartobag$create(ResourceKey<Level> dimension,int centerX,int centerZ,
            byte scale,ByteBuffer colors,boolean tracking,boolean unlimited,boolean locked,
            List<MapBanner> banners,List<MapFrame> frames){
        throw new AssertionError();
    }
}
