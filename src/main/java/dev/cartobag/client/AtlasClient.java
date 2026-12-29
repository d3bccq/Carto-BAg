package dev.cartobag.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.cartobag.CartographerBag;
import dev.cartobag.BagEquipment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

final class AtlasClient {
    static final KeyMapping OPEN = new KeyMapping("key.cartobag.map", InputConstants.KEY_M,
            KeyMapping.Category.INVENTORY);
    private static ClientLevel world;
    private static Survey survey;

    static void init() {
        KeyMappingHelper.registerKeyMapping(OPEN);
        MapPrinter.init();
        PaperClient.init();
        Reader.init();
        ClientTickEvents.END_CLIENT_TICK.register(AtlasClient::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (survey != null) survey.detach();
            Survey.finish();
        });
    }

    static boolean wearing(Minecraft mc) {
        return mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()
                && BagEquipment.get(mc.player).getItem() == CartographerBag.bag;
    }

    private static void tick(Minecraft mc) {
        if (world != mc.level) {
            if (survey != null) survey.detach();
            if(mc.level==null) Survey.disconnect();
            world = mc.level;
            survey = null;
        }
        boolean equipped = wearing(mc);
        if (equipped && CartographerBag.canMap(world,PaperClient.bag())) {
            if (survey == null) survey = new Survey(mc);
            survey.tick(mc);
        } else if (survey != null) {
            survey.detach();
            survey = null;
        }
        if (mc.gui.screen() instanceof AtlasScreen screen && !screen.uses(survey)) mc.gui.setScreen(null);
        while (OPEN.consumeClick()) {
            if (mc.player == null || mc.gui.screen() != null || mc.gui.overlay() != null) continue;
            if (survey != null) {
                mc.gui.setScreen(new AtlasScreen(survey));
            } else {
                mc.gui.hud.setOverlayMessage(Component.translatable(
                        !equipped ? "cartobag.not_equipped" : world!=null && world.dimension()==Level.NETHER
                                ? "cartobag.nether.required" : world!=null && world.dimension()==Level.END
                                ? "cartobag.end.required" : "cartobag.other_world"), false);
            }
        }
        Reader.tick(mc);
    }
}

