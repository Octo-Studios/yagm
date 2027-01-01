package it.hurts.sskirillss.yagm.client.particle;

import it.hurts.sskirillss.yagm.client.particle.options.GhostlyFogParticleOptions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.NotNull;

public class GhostlyFogParticle extends SingleQuadParticle {

    private final float initialSize;
    private final float targetSize;
    private final float rotation;
    private final float spin;
    private final SpriteSet sprites;

    protected GhostlyFogParticle(ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, GhostlyFogParticleOptions options, SpriteSet sprites, TextureAtlasSprite sprite) {
        super(level, x, y, z, xSpeed, ySpeed, zSpeed, sprite);

        this.sprites = sprites;

        int lifetimeLimit = Math.max(1, options.getLifetimeLimit());
        this.lifetime = Math.min(lifetimeLimit, 46 + this.random.nextInt(24));

        this.initialSize = 0.55F + this.random.nextFloat() * 0.35F;
        this.targetSize = this.initialSize * (1.8F + this.random.nextFloat() * 0.8F);
        this.quadSize = this.initialSize;

        this.rotation = this.random.nextFloat() * Mth.TWO_PI;
        this.spin = (this.random.nextFloat() - 0.5F) * 0.012F;

        this.gravity = -0.002F;
        this.friction = 0.93F;
        this.hasPhysics = false;
        this.alpha = 0F;

        this.rCol = options.getColor().x();
        this.gCol = options.getColor().y();
        this.bCol = options.getColor().z();

        this.xd = xSpeed;
        this.yd = ySpeed;
        this.zd = zSpeed;
    }

    @Override
    public void tick() {
        super.tick();

        float progress = this.age / (float) this.lifetime;
        float fadeIn = Mth.clamp(progress / 0.18F, 0F, 1F);
        float fadeOut = Mth.clamp((1F - progress) / 0.18F, 0F, 1F);

        this.alpha = 0.15F * fadeIn * fadeOut;
        this.quadSize = Mth.lerp(Mth.clamp(progress, 0F, 1F), this.initialSize, this.targetSize);

        this.oRoll = this.roll;
        this.roll = -(this.rotation + this.age * this.spin);

        this.setSpriteFromAge(this.sprites);
    }

    @Override
    public float getQuadSize(float partialTick) {
        return this.quadSize;
    }

    @Override
    protected int getLightCoords(float partialTick) {
        return LightCoordsUtil.FULL_BRIGHT;
    }

    @Override
    public @NotNull SingleQuadParticle.Layer getLayer() {
        return SingleQuadParticle.Layer.TRANSLUCENT;
    }

    @Override
    public @NotNull ParticleRenderType getGroup() {
        return ParticleRenderType.SINGLE_QUADS;
    }

    public static class Provider implements ParticleProvider<GhostlyFogParticleOptions> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(@NotNull GhostlyFogParticleOptions options, @NotNull ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, @NotNull RandomSource random) {
            return new GhostlyFogParticle(level, x, y, z, xSpeed, ySpeed, zSpeed, options, this.sprites, this.sprites.first());
        }
    }
}
