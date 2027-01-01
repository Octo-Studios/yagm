package it.hurts.sskirillss.yagm.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import it.hurts.sskirillss.yagm.YAGMCommon;
import it.hurts.sskirillss.yagm.client.model.GhostEntityModel;
import it.hurts.sskirillss.yagm.client.renderer.state.GhostEntityRenderState;
import it.hurts.sskirillss.yagm.component.ghost_mode.GhostMood;
import it.hurts.sskirillss.yagm.entity.GhostEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

public class GhostEntityRenderer extends MobRenderer<GhostEntity, GhostEntityRenderState, GhostEntityModel> {

    public GhostEntityRenderer(EntityRendererProvider.Context context) {
        super(context, new GhostEntityModel(context.bakeLayer(GhostEntityModel.LAYER_LOCATION)), 0.0f);
    }

    @Override
    public GhostEntityRenderState createRenderState() {
        return new GhostEntityRenderState();
    }

    @Override
    public void extractRenderState(GhostEntity entity, GhostEntityRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);

        state.moodTextureName = entity.getMoodTextureName();
    }

    @Override
    protected void scale(GhostEntityRenderState state, PoseStack poseStack) {
        if (state.isBaby) {
            poseStack.scale(0.5f, 0.5f, 0.5f);
        }
    }

    @Override
    protected void setupRotations(GhostEntityRenderState state, PoseStack poseStack, float yRot, float partialTick) {
        super.setupRotations(state, poseStack, yRot, partialTick);

        poseStack.rotateDegrees(Axis.XN, state.bodyRot);
    }

    @Override
    protected int getBlockLightLevel(GhostEntity entity, BlockPos pos) {
        return 15;
    }

    @Override
    public Identifier getTextureLocation(GhostEntityRenderState state) {
        String moodTexture = state.moodTextureName;

        if (state.isBaby && GhostMood.DEFAULT.getTextureName().equals(moodTexture)) {
            moodTexture = GhostMood.HAPPY.getTextureName();
        }

        return YAGMCommon.id("textures/entity/" + moodTexture + ".png");
    }
}
