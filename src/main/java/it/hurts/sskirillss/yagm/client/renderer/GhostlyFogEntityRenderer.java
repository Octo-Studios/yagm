package it.hurts.sskirillss.yagm.client.renderer;

import it.hurts.sskirillss.yagm.entity.GhostlyFogEntity;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

/**
 * The ghostly fog is driven by particles; the entity itself has no geometry to draw.
 */
public class GhostlyFogEntityRenderer extends EntityRenderer<GhostlyFogEntity, EntityRenderState> {

    public GhostlyFogEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public EntityRenderState createRenderState() {
        return new EntityRenderState();
    }
}
