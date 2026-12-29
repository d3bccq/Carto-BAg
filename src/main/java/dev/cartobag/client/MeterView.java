package dev.cartobag.client;

import dev.cartobag.Odometer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Rebuilt only when the worn stack changes, not once per frame. */
final class MeterView {
    private static final int[] COLORS={0xffd4ddea,0xff9ee574,0xff51dfcc,0xff77baff,0xffd898ff,0xffffcf57};
    final String number;
    final int color;
    final float fraction;
    final List<Component> tooltip=new ArrayList<>();

    private static String format(long value){
        return String.format(Locale.ROOT,"%,d",value).replace(',',' ');
    }
    MeterView(ItemStack bag){
        long n=Odometer.count(bag);
        int tier=Odometer.tier(n);
        color=COLORS[tier];
        number=format(n);
        tooltip.add(Component.translatable("cartobag.odometer.total",number).withColor(color & 0xffffff));
        var rank=Component.translatable("cartobag.odometer.rank."+tier);
        tooltip.add(Component.translatable("cartobag.odometer.rank",tier+1,Odometer.TIERS,rank)
                .withColor(color & 0xffffff));
        if(tier+1<Odometer.TIERS){
            int start=Odometer.threshold(tier),end=Odometer.threshold(tier+1);
            fraction=(n-start)/(float)(end-start);
            tooltip.add(Component.translatable("cartobag.odometer.next",format(end-n)).withStyle(ChatFormatting.GRAY));
        }else fraction=1;
    }

    static void addTooltip(List<Component> lines,ItemStack bag){
        lines.addAll(new MeterView(bag).tooltip);
    }
}
