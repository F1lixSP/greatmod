package com.great.greatmod;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

public class ClientEvents {
    static final String CAT = "key.categories.greatmod";

    private static KeyMapping mk(String name, int key) {
        return new KeyMapping("key.greatmod." + name, KeyConflictContext.IN_GAME,
                InputConstants.Type.KEYSYM, key, CAT);
    }

    /** El indice en este arreglo = id de la accion (ver Abilities). */
    static final KeyMapping[] KEYS = new KeyMapping[] {
            mk("transform",   InputConstants.KEY_G),  // 0
            mk("red_eye",     InputConstants.KEY_R),  // 1
            mk("fusion",      InputConstants.KEY_V),  // 2
            mk("sword",       InputConstants.KEY_Y),  // 3
            mk("punch",       InputConstants.KEY_Z),  // 4
            mk("cleave",      InputConstants.KEY_X),  // 5
            mk("aura",        InputConstants.KEY_C),  // 6
            mk("uncuttable",  InputConstants.KEY_B),  // 7
            mk("bear_garbs",  InputConstants.KEY_N),  // 8
            mk("behead",      InputConstants.KEY_M),  // 9
            mk("dash",        InputConstants.KEY_H)   // 10
    };

    @Mod.EventBusSubscriber(modid = GreatMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ModBus {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent e) {
            for (KeyMapping k : KEYS) e.register(k);
        }

        @SubscribeEvent
        public static void addLayers(EntityRenderersEvent.AddLayers e) {
            for (String skin : e.getSkins()) {
                EntityRenderer<? extends Player> r = e.getSkin(skin);
                if (r instanceof PlayerRenderer pr) pr.addLayer(new GreatLayer(pr));
            }
        }
    }

    @Mod.EventBusSubscriber(modid = GreatMod.MODID, value = Dist.CLIENT)
    public static class ForgeBus {
        @SubscribeEvent
        public static void onTick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) return;
            for (int i = 0; i < KEYS.length; i++) {
                while (KEYS[i].consumeClick()) {
                    Net.CHANNEL.sendToServer(new ActionPacket(i));
                }
            }
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
            ClientState.clear();
        }
    }
}
