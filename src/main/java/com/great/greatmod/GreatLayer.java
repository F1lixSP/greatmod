package com.great.greatmod;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Dibuja a Great: reemplaza por completo al cuerpo del jugador (el cuerpo original se oculta en ClientEvents)
 * y aplica las animaciones especiales de cada habilidad.
 */
public class GreatLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    private static ResourceLocation tex(String n) {
        return new ResourceLocation(GreatMod.MODID, "textures/entity/" + n + ".png");
    }

    private static final ResourceLocation[] SKIN = { null, tex("great"), tex("great_red"), tex("great_fusion") };
    private static final ResourceLocation[] GLOW = { null, null, tex("great_red_glow"), tex("great_fusion_glow") };
    private static final ResourceLocation BURNER_GLOW = tex("great_burner_glow");

    private final PlayerModel<AbstractClientPlayer> model;

    public GreatLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
        this.model = new PlayerModel<>(
                LayerDefinition.create(PlayerModel.createMesh(new CubeDeformation(0.0F), false), 64, 64).bakeRoot(),
                false);
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer p,
                       float limbSwing, float limbSwingAmount, float partialTick,
                       float ageInTicks, float netHeadYaw, float headPitch) {
        int raw = ClientState.get(p.getUUID());
        int st = raw & 3;
        boolean burner = (raw & 4) != 0;
        boolean guard = (raw & 8) != 0;
        if (st <= 0 || p.isInvisible()) return;

        getParentModel().copyPropertiesTo(model);
        model.prepareMobModel(p, limbSwing, limbSwingAmount, partialTick);
        model.setupAnim(p, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        model.setAllVisible(true);

        ClientAnim.Entry an = ClientAnim.get(p.getUUID());
        float pr = ClientAnim.progress(p.getUUID(), partialTick);
        if (an != null && pr >= 0f) GreatAnim.apply(model, an.anim, pr);
        else if (guard) GreatAnim.apply(model, GreatAnim.GUARD, 0.5f);

        int overlay = LivingEntityRenderer.getOverlayCoords(p, 0.0F);
        model.renderToBuffer(ps, buf.getBuffer(RenderType.entityCutoutNoCull(SKIN[st])), light, overlay, 1f, 1f, 1f, 1f);
        if (GLOW[st] != null) {
            model.renderToBuffer(ps, buf.getBuffer(RenderType.eyes(GLOW[st])), 0xF000F0,
                    OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);
        }
        if (burner) {
            model.renderToBuffer(ps, buf.getBuffer(RenderType.eyes(BURNER_GLOW)), 0xF000F0,
                    OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);
        }
    }
}
