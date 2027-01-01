package it.hurts.sskirillss.yagm.client.renderer.state;

import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

public class FallingGraveRenderState extends EntityRenderState {

    public final BlockModelRenderState blockModel = new BlockModelRenderState();

    public float graveRotation;
}
