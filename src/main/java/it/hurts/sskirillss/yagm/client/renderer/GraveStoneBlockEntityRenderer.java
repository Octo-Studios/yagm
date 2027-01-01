package it.hurts.sskirillss.yagm.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import it.hurts.sskirillss.yagm.block.GraveStoneBlock;
import it.hurts.sskirillss.yagm.block.entity.GraveStoneBlockEntity;
import it.hurts.sskirillss.yagm.client.renderer.state.GraveStoneRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

public class GraveStoneBlockEntityRenderer implements BlockEntityRenderer<GraveStoneBlockEntity, GraveStoneRenderState> {

    private final BlockModelResolver blockModelResolver;

    public GraveStoneBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.blockModelResolver = context.blockModelResolver();
    }

    @Override
    public GraveStoneRenderState createRenderState() {
        return new GraveStoneRenderState();
    }

    @Override
    public void extractRenderState(GraveStoneBlockEntity blockEntity, GraveStoneRenderState state, float partialTick, Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay crumblingOverlay) {
        BlockEntityRenderState.extractBase(blockEntity, state, crumblingOverlay);

        state.renderModel = false;

        Level level = blockEntity.getLevel();
        if (level == null) return;

        BlockPos pos = blockEntity.getBlockPos();
        BlockState worldState = level.getBlockState(pos);

        if (worldState.hasProperty(GraveStoneBlock.HALF) && worldState.getValue(GraveStoneBlock.HALF) == DoubleBlockHalf.UPPER)
            return;

        if (worldState.isAir()) return;

        BlockState modelState = worldState;

        if (modelState.hasProperty(GraveStoneBlock.HALF)) {
            modelState = modelState.setValue(GraveStoneBlock.HALF, DoubleBlockHalf.LOWER);
        }

        if (modelState.hasProperty(GraveStoneBlock.WATERLOGGED)) {
            modelState = modelState.setValue(GraveStoneBlock.WATERLOGGED, false);
        }

        state.renderModel = true;
        this.blockModelResolver.update(state.blockModel, modelState, BlockDisplayContext.create());
    }

    @Override
    public void submit(GraveStoneRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState cameraRenderState) {
        if (!state.renderModel || state.blockModel.isEmpty()) return;

        state.blockModel.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }
}
