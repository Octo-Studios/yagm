package it.hurts.sskirillss.yagm.client.renderer.state;

import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;

public class GraveStoneRenderState extends BlockEntityRenderState {

    public final BlockModelRenderState blockModel = new BlockModelRenderState();

    public boolean renderModel;
}
