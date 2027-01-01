package it.hurts.sskirillss.yagm.client;

import it.hurts.sskirillss.yagm.YAGMCommon;
import it.hurts.sskirillss.yagm.client.model.GhostEntityModel;
import it.hurts.sskirillss.yagm.client.network.RestoreKeyActivationHandler;
import it.hurts.sskirillss.yagm.client.overlays.GraveInventoryHudRenderer;
import it.hurts.sskirillss.yagm.client.particle.FireParticle;
import it.hurts.sskirillss.yagm.client.particle.GhostlyFogParticle;
import it.hurts.sskirillss.yagm.client.particle.GroundDustParticle;
import it.hurts.sskirillss.yagm.client.renderer.FallingGraveEntityRenderer;
import it.hurts.sskirillss.yagm.client.renderer.GhostEntityRenderer;
import it.hurts.sskirillss.yagm.client.renderer.GhostlyFogEntityRenderer;
import it.hurts.sskirillss.yagm.client.renderer.GraveStoneBlockEntityRenderer;
import it.hurts.sskirillss.yagm.init.BlockEntityRegistry;
import it.hurts.sskirillss.yagm.init.EntityRegistry;
import it.hurts.sskirillss.yagm.init.ParticleRegistry;
import it.hurts.sskirillss.yagm.network.packet.RestoreKeyActivationPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

public class YAGMClient {

    public static void init() {
        registerModelLayers();
        registerEntityRenderers();
        registerParticleProviders();
        registerPacketReceiver();
        registerHud();
    }

    private static void registerModelLayers() {
        ModelLayerRegistry.registerModelLayer(GhostEntityModel.LAYER_LOCATION, GhostEntityModel::createBodyLayer);
    }

    private static void registerEntityRenderers() {
        EntityRendererRegistry.register(EntityRegistry.FALLING_GRAVE.get(), FallingGraveEntityRenderer::new);
        EntityRendererRegistry.register(EntityRegistry.GHOST.get(), GhostEntityRenderer::new);
        EntityRendererRegistry.register(EntityRegistry.GHOSTLY_FOG.get(), GhostlyFogEntityRenderer::new);
        BlockEntityRendererRegistry.register(BlockEntityRegistry.GRAVE_STONE.get(), GraveStoneBlockEntityRenderer::new);
    }

    private static void registerParticleProviders() {
        ParticleProviderRegistry registry = ParticleProviderRegistry.getInstance();

        registry.register(ParticleRegistry.GRAVE_DUST_FLAT.get(), GroundDustParticle.Provider::new);
        registry.register(ParticleRegistry.GHOSTLY_FOG.get(), GhostlyFogParticle.Provider::new);
        registry.register(ParticleRegistry.CANDLE_FLAME.get(), FireParticle.Provider::new);
    }

    private static void registerPacketReceiver() {
        ClientPlayNetworking.registerGlobalReceiver(RestoreKeyActivationPacket.TYPE, (packet, context) -> {
            context.client().execute(() -> RestoreKeyActivationHandler.handle(packet));
        });
    }

    private static void registerHud() {
        HudElementRegistry.addLast(YAGMCommon.id("grave_inventory"), GraveInventoryHudRenderer::onRenderHud);
    }
}
