package com.great.greatmod;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.ViewportEvent;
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
            mk("dash",        InputConstants.KEY_H),  // 10
            mk("blow",        InputConstants.KEY_J),  // 11
            mk("burner",      InputConstants.KEY_K),  // 12
            mk("supernova",   InputConstants.KEY_U),  // 13
            mk("guard",       InputConstants.KEY_I)   // 14
    };

    /** Tecla solo de cliente: activa/desactiva la camara automatica en tercera persona al usar habilidades. */
    static final KeyMapping AUTOCAM = mk("autocam", InputConstants.KEY_O);

    @Mod.EventBusSubscriber(modid = GreatMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ModBus {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent e) {
            for (KeyMapping k : KEYS) e.register(k);
            e.register(AUTOCAM);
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
            ClientAnim.tickCamera();
            while (AUTOCAM.consumeClick()) {
                ClientAnim.AUTO_CAM = !ClientAnim.AUTO_CAM;
                mc.player.displayClientMessage(Component.literal(ClientAnim.AUTO_CAM
                        ? "§7Cámara automática en habilidades: §aACTIVADA" : "§7Cámara automática en habilidades: §cDESACTIVADA"), true);
            }
            for (int i = 0; i < KEYS.length; i++) {
                while (KEYS[i].consumeClick()) {
                    Net.CHANNEL.sendToServer(new ActionPacket(i, Screen.hasAltDown()));
                }
            }
        }

        /** Oculta el cuerpo original: GreatLayer dibuja el cuerpo de Great (con sus animaciones) en su lugar. */
        @SubscribeEvent
        public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> e) {
            if (e.getEntity() instanceof AbstractClientPlayer p
                    && (ClientState.get(p.getUUID()) & 3) > 0 && !p.isInvisible()) {
                Object m = e.getRenderer().getModel();
                if (m instanceof PlayerModel<?> pm) pm.setAllVisible(false);
            }
        }

        @SubscribeEvent
        public static void onCamera(ViewportEvent.ComputeCameraAngles e) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) return;
            ClientAnim.Entry an = ClientAnim.get(mc.player.getUUID());
            if (an == null) return;
            float t = ClientAnim.progress(mc.player.getUUID(), (float) e.getPartialTick());
            if (t < 0f) return;
            float amt = GreatAnim.shake(an.anim, t);
            if (amt <= 0f) return;
            float tt = mc.level.getGameTime() + (float) e.getPartialTick();
            e.setPitch(e.getPitch() + (float) Math.sin(tt * 2.3f) * amt * 0.6f);
            e.setYaw(e.getYaw() + (float) Math.sin(tt * 3.1f + 1f) * amt * 0.6f);
            e.setRoll(e.getRoll() + (float) Math.sin(tt * 2.7f) * amt * 0.5f);
        }

        @SubscribeEvent
        public static void onFov(ComputeFovModifierEvent e) {
            ClientAnim.Entry an = ClientAnim.get(e.getPlayer().getUUID());
            if (an == null) return;
            float t = ClientAnim.progress(e.getPlayer().getUUID(), 0f);
            if (t < 0f) return;
            if (an.anim == GreatAnim.CHARGE) e.setNewFovModifier(e.getNewFovModifier() * (1f - 0.18f * t));
            else if (an.anim == GreatAnim.RELEASE) e.setNewFovModifier(e.getNewFovModifier() * (1f + 0.35f * (1f - t)));
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
            ClientState.clear();
            ClientAnim.clear();
        }
    }
}
