package dev.cartobag;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

public final class CartographerBag implements ModInitializer {
    public static final String ID = "cartobag";
    public static final Identifier BAG_ID = Identifier.fromNamespaceAndPath(ID, "cartographer_bag");
    public static final ResourceKey<Item> BAG_KEY = ResourceKey.create(Registries.ITEM, BAG_ID);
    public static Item bag, pencil, flag, paperStack;

    // IDs 0 and 1 retain the existing Overworld / Nether wire representation.
    public static final int OVERWORLD=0, NETHER=1, END=2;
    public static int dimensionCode(net.minecraft.world.level.Level level){
        var dim=level.dimension();
        if(dim==net.minecraft.world.level.Level.OVERWORLD)return OVERWORLD;
        if(dim==net.minecraft.world.level.Level.NETHER)return NETHER;
        if(dim==net.minecraft.world.level.Level.END)return END;
        return -1;
    }

    public static boolean canMap(net.minecraft.world.level.Level level,net.minecraft.world.item.ItemStack bag){
        if(level==null || bag.getItem()!=CartographerBag.bag)return false;
        return switch(dimensionCode(level)){
            case OVERWORLD -> true;
            case NETHER -> BagPatch.NETHER.installed(bag);
            case END -> BagPatch.END.installed(bag);
            default -> false;
        };
    }

    @Override
    public void onInitialize() {
        var properties = new Item.Properties().setId(BAG_KEY).stacksTo(1);
        bag = Registry.register(BuiltInRegistries.ITEM, BAG_KEY, new Item(properties));
        var pencilKey=ResourceKey.create(Registries.ITEM,Identifier.fromNamespaceAndPath(ID,"cartographer_pencil"));
        var flagKey=ResourceKey.create(Registries.ITEM,Identifier.fromNamespaceAndPath(ID,"cartographer_flag"));
        pencil=Registry.register(BuiltInRegistries.ITEM,pencilKey,new Item(new Item.Properties().setId(pencilKey).stacksTo(1)));
        flag=Registry.register(BuiltInRegistries.ITEM,flagKey,new Item(new Item.Properties().setId(flagKey).stacksTo(1)));
        var stackKey=ResourceKey.create(Registries.ITEM,Identifier.fromNamespaceAndPath(ID,"paper_stack"));
        paperStack=Registry.register(BuiltInRegistries.ITEM,stackKey,new Item(new Item.Properties().setId(stackKey).stacksTo(16)));
        BagEquipment.init();
        BagPatch.init();
        Pencil.init();
        Flags.init();
        Reading.init();
        PaperSupply.init();
        MapExport.init();
        var tools = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
                Identifier.withDefaultNamespace("tools_and_utilities"));
        CreativeModeTabEvents.modifyOutputEvent(tools).register(output -> {
            for (Item item : new Item[]{bag, pencil, flag, BagPatch.NETHER.item(), BagPatch.END.item(), BagPatch.ODOMETER.item(), paperStack}) {
                output.accept(item);
                if (output.getSearchTabStacks().stream().noneMatch(stack -> stack.getItem() == item))
                    output.getSearchTabStacks().add(item.getDefaultInstance());
            }
        });
    }
}

