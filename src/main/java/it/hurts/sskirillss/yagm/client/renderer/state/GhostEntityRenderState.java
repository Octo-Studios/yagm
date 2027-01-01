package it.hurts.sskirillss.yagm.client.renderer.state;

import it.hurts.sskirillss.yagm.component.ghost_mode.GhostMood;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class GhostEntityRenderState extends LivingEntityRenderState {

    public String moodTextureName = GhostMood.DEFAULT.getTextureName();
}
