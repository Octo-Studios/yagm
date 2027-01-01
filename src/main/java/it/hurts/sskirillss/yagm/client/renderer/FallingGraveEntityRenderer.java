package it.hurts.sskirillss.yagm.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import it.hurts.sskirillss.yagm.client.renderer.state.FallingGraveRenderState;
import it.hurts.sskirillss.yagm.entity.FallingGraveEntity;
import it.hurts.sskirillss.yagm.util.VariantUtils;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public class FallingGraveEntityRenderer extends EntityRenderer<FallingGraveEntity, FallingGraveRenderState> {

    private final BlockModelResolver blockModelResolver;

    public FallingGraveEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blockModelResolver = context.getBlockModelResolver();
        this.shadowRadius = 0.0f;
    }

    @Override
    public FallingGraveRenderState createRenderState() {
        return new FallingGraveRenderState();
    }

    @Override
    public void extractRenderState(FallingGraveEntity entity, FallingGraveRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);

        state.graveRotation = entity.getGraveRotation(partialTick);

        Identifier variantId = entity.getVariantId();
        String variantStr = variantId != null ? variantId.toString() : null;

        Block block = VariantUtils.getVariantId(variantStr, entity.getGraveLevel());
        BlockState blockState = block.defaultBlockState();

        if (blockState.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            blockState = blockState.setValue(BlockStateProperties.HORIZONTAL_FACING, entity.getFacing());
        }

        this.blockModelResolver.update(state.blockModel, blockState, BlockDisplayContext.create());
    }

    @Override
    public void submit(FallingGraveRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState cameraRenderState) {
        poseStack.pushPose();

        poseStack.translate(-0.5, 0.0, -0.5);
        poseStack.translate(0.5, 0.5, 0.5);
        poseStack.rotateDegrees(Axis.YP, state.graveRotation);
        poseStack.translate(-0.5, -0.5, -0.5);

        if (!state.blockModel.isEmpty()) {
            state.blockModel.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        }

        poseStack.popPose();

        super.submit(state, poseStack, collector, cameraRenderState);
    }
}
