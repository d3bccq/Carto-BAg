package dev.cartobag;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Mileage belongs to the stack. Sewing on the patch exposes the accumulated reading. */
public final class Odometer {
    private static final String KEY="cartobag:recorded_chunks";
    private static final int[] MARKS={0,1_000,5_000,15_000,50_000,100_000};
    public static final int TIERS=MARKS.length;

    private static long read(CompoundTag tag){
        return Math.max(0L,tag.getLongOr(KEY,0L));
    }
    static void record(CompoundTag tag,int chunks){
        tag.putLong(KEY,Math.min(read(tag),Long.MAX_VALUE-chunks)+chunks);
    }
    public static long count(ItemStack bag){
        var data=bag.get(DataComponents.CUSTOM_DATA);
        return data==null?0:read(data.copyTag());
    }
    public static int tier(long count){
        int i=0;
        while(i+1<TIERS && count>=MARKS[i+1])i++;
        return i;
    }
    public static int threshold(int tier){return MARKS[tier];}
    private Odometer(){}
}
