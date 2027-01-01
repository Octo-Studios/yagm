package it.hurts.sskirillss.yagm.entity;

import net.minecraft.world.damagesource.DamageSource;
import it.hurts.sskirillss.yagm.api.compat.placement.GravePlacementLoader;
import it.hurts.sskirillss.yagm.api.variant.IGraveVariant;
import it.hurts.sskirillss.yagm.api.variant.registry.GraveVariantRegistry;
import it.hurts.sskirillss.yagm.block.entity.GraveStoneBlockEntity;
import it.hurts.sskirillss.yagm.client.particle.options.GroundDustParticleOptions;
import it.hurts.sskirillss.yagm.component.level.GraveStoneLevels;
import it.hurts.sskirillss.yagm.component.placement.GravePlacementResult;
import it.hurts.sskirillss.yagm.component.placement.GravePlacementService;
import it.hurts.sskirillss.yagm.component.placement.GravePositionResolver;
import it.hurts.sskirillss.yagm.data.gravedata.GraveDataManager;
import it.hurts.sskirillss.yagm.init.ConfigRegistry;
import it.hurts.sskirillss.yagm.init.EntityRegistry;
import it.hurts.sskirillss.yagm.nbt.keys.NbtKeys;
import it.hurts.sskirillss.yagm.util.PlaceableUtils;
import it.hurts.sskirillss.yagm.util.GravePayloadUtils;
import it.hurts.sskirillss.yagm.util.VariantUtils;
import it.hurts.sskirillss.yagm.vec3.FallingGraveMotionConfig;
import lombok.extern.slf4j.Slf4j;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@SuppressWarnings("deprecation")
@Slf4j
public class FallingGraveEntity extends Entity {
    private static final EntityDataAccessor<Integer> DATA_LEVEL = SynchedEntityData.defineId(FallingGraveEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_ROTATION = SynchedEntityData.defineId(FallingGraveEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<String> DATA_VARIANT = SynchedEntityData.defineId(FallingGraveEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_FACING = SynchedEntityData.defineId(FallingGraveEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_ROT_SPEED = SynchedEntityData.defineId(FallingGraveEntity.class, EntityDataSerializers.FLOAT);

    private CompoundTag graveData;
    private UUID ownerUUID;
    private String ownerName;
    private boolean voidRecovery = false;
    private GraveStoneLevels graveLevel = GraveStoneLevels.GRAVESTONE_LEVEL_1;
    private Direction facing = Direction.NORTH;
    @Nullable
    private Identifier variantId;

    private static final NbtKeys KEYS = NbtKeys.INSTANCE;

    private static final FallingGraveMotionConfig MOTION = FallingGraveMotionConfig.DEFAULT;

    private float rotationSpeed;
    private float prevRotation;
    private int lifetime = 0;
    private boolean graveHandled = false;
    private boolean ward = false;
    private static final TicketType FALLING_GRAVE_TICKET = new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING);

    private final Set<Long> ticket = new HashSet<>();

    public FallingGraveEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = false;
    }

    public static FallingGraveEntity create(Level level, Vec3 position, Vec3 velocity, CompoundTag graveData, GraveStoneLevels graveLevel, UUID ownerUUID, String ownerName, Direction facing) {
        return create(level, position, velocity, graveData, graveLevel, ownerUUID, ownerName, facing, false);
    }

    public static FallingGraveEntity create(Level level, Vec3 position, Vec3 velocity, CompoundTag graveData, GraveStoneLevels graveLevel, UUID ownerUUID, String ownerName, Direction facing, boolean voidRecovery) {
        FallingGraveEntity entity = new FallingGraveEntity(EntityRegistry.FALLING_GRAVE.get(), level);
        entity.setPos(position);
        entity.setDeltaMovement(velocity);
        entity.graveData = graveData;
        entity.graveLevel = graveLevel;
        entity.ownerUUID = ownerUUID;
        entity.ownerName = ownerName;
        entity.voidRecovery = voidRecovery;
        entity.facing = facing;
        entity.rotationSpeed = MOTION.randomRotSpeed(level.getRandom());

        BlockPos blockPos = BlockPos.containing(position);

        if (graveData.contains(KEYS.getVariantId())) {
            Identifier existingVariant = Identifier.tryParse(graveData.getStringOr(KEYS.getVariantId(), ""));
            if (existingVariant != null) {
                entity.variantId = existingVariant;
                entity.entityData.set(DATA_VARIANT, existingVariant.toString());
            }
        } else {
            IGraveVariant variant = GraveVariantRegistry.getFor(level, blockPos);
            if (variant != null) {
                entity.variantId = variant.getId();
                graveData.putString(KEYS.getVariantId(), variant.getId().toString());
                entity.entityData.set(DATA_VARIANT, variant.getId().toString());
            }
        }

        entity.entityData.set(DATA_LEVEL, graveLevel.ordinal());
        entity.entityData.set(DATA_ROTATION, 0f);
        entity.entityData.set(DATA_FACING, facing.get2DDataValue());
        entity.entityData.set(DATA_ROT_SPEED, entity.rotationSpeed);
        if (level instanceof ServerLevel) {
            entity.getChunkT();
        }

        return entity;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.@NotNull Builder builder) {
        builder.define(DATA_LEVEL, 0);
        builder.define(DATA_ROTATION, 0f);
        builder.define(DATA_VARIANT, "");
        builder.define(DATA_FACING, Direction.NORTH.get2DDataValue());
        builder.define(DATA_ROT_SPEED, 20f);
    }

    @Override
    public void tick() {
        super.tick();
        lifetime++;

        if (!level().isClientSide()) {
            updateChunkTickets();
        }

        prevRotation = entityData.get(DATA_ROTATION);
        if (!onGround()) {
            entityData.set(DATA_ROTATION, (prevRotation + entityData.get(DATA_ROT_SPEED)) % 360f);
        }

        if (!level().isClientSide()) {
            if (shouldDiscardAfterRestoreKeyUse()) {
                graveHandled = true;
                discard();
                return;
            }

            if (this.getY() < level().getMinY() + 2) {
                placeGrave();
                return;
            }

            Vec3 motion = getDeltaMovement();
            setDeltaMovement(MOTION.applyPhysics(motion));
            move(MoverType.SELF, getDeltaMovement());

            if (GravePlacementLoader.handleFallingCollision(this, motion, MOTION.getGravity()))
                return;

            var placementPos = BlockPos.containing(GravePlacementLoader.getPlacementPosition(this));
            boolean shouldPlace = onGround();

            if (!shouldPlace && motion.y < 0) {
                var belowPos = placementPos.below();
                BlockState belowState = level().getBlockState(belowPos);

                if (belowState.isSuffocating(level(), belowPos) || belowState.isSolid()) {
                    var state = level().getBlockState(placementPos);

                    if (!state.isAir() && !state.canBeReplaced()) {
                        shouldPlace = true;
                    }
                }
            }

            if (!shouldPlace && lifetime > 1200 && canPlace(placementPos)) {
                shouldPlace = PlaceableUtils.getNearFalling(level(), placementPos, 1, 2, PlaceableUtils.getGraveHeight(graveLevel)) != null;
            }

            if (shouldPlace) {
                placeGrave();
            }
        } else {
            if (!onGround()) {
                var motion = getDeltaMovement();
                setDeltaMovement(MOTION.applyPhysics(motion));
                move(MoverType.SELF, getDeltaMovement());
                GravePlacementLoader.handleFallingCollision(this, motion, MOTION.getGravity());
            }
        }
    }

    private boolean shouldDiscardAfterRestoreKeyUse() {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        if (graveData == null || graveData.read(KEYS.getId(), UUIDUtil.CODEC).isEmpty()) {
            return false;
        }

        UUID graveId = graveData.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null);
        return GraveDataManager.get(serverLevel).isRestoreKeyConsumed(graveId);
    }

    @Override
    public void remove(@NotNull RemovalReason reason) {
        if (!level().isClientSide() && !graveHandled && reason.shouldDestroy()) {
            if (!ward) {
                ward = true;

                UUID graveId;

                if (graveData != null && graveData.read(KEYS.getId(), UUIDUtil.CODEC).isPresent()) {
                    graveId = graveData.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null);
                } else {
                    graveId = null;
                }

                log.warn("Prevented removal of falling grave {} with reason {} before placement at {} in {}",
                        graveId, reason, blockPosition(), level().dimension().identifier());
            }
            return;
        }

        if (!level().isClientSide() && level() instanceof ServerLevel serverLevel) {
            for (Long chunkId : ticket) {
                ChunkPos chunk = ChunkPos.unpack(chunkId);
                serverLevel.getChunkSource().removeTicketWithRadius(FALLING_GRAVE_TICKET, chunk, 2);
            }

            ticket.clear();
        }
        super.remove(reason);
    }

    private void placeGrave() {
        if (graveHandled) return;
        graveHandled = true;
        handleGravePlacement();
        discard();
    }

    private void handleGravePlacement() {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }

        if (isGravePlacedTick(serverLevel)) {
            return;
        }

        var landingPos = GravePositionResolver.fallingLand(serverLevel, GravePlacementLoader.getPlacementPosition(this), voidRecovery);
        if (tryPlaceGrave(serverLevel, landingPos)) return;

        if (!level().isClientSide()) {
            if (!voidRecovery) {
                BlockPos altPos = PlaceableUtils.getNearFalling(serverLevel, landingPos, ConfigRegistry.CONFIG.getSupportSearchRadius(), 2, PlaceableUtils.getGraveHeight(graveLevel));
                if (altPos != null && tryPlaceGrave(serverLevel, altPos)) return;
            }

            if (graveData == null) return;

            if (tryPlaceGrave(serverLevel, landingPos, true)) return;

            UUID graveId;

            if (graveData.read(KEYS.getId(), UUIDUtil.CODEC).isPresent()) {
                graveId = graveData.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null);
            } else {
                graveId = null;
            }

            log.warn("Unable to place falling grave {} near {} in {}; dropping its contents as a fallback", graveId, landingPos, serverLevel.dimension().identifier());

            GravePlacementService.dropUnplacedGrave(serverLevel, landingPos, graveData);
        }
    }

    private boolean tryPlaceGrave(ServerLevel level, BlockPos pos) {
        return tryPlaceGrave(level, pos, false);
    }

    private boolean tryPlaceGrave(ServerLevel level, BlockPos pos, boolean withSupport) {
        CompoundTag dataToLoad = resolvePlacementData();
        if (dataToLoad == null) {
            return false;
        }

        GravePlacementResult result = withSupport
                ? GravePlacementService.placeFallingWithSupport(level, pos, dataToLoad, graveLevel, ownerUUID, ownerName, facing, variantId, voidRecovery)
                : GravePlacementService.placeFalling(level, pos, dataToLoad, graveLevel, ownerUUID, ownerName, facing, variantId, voidRecovery);
        if (!result.placed()) {
            return false;
        }

        BlockPos placedPos = result.pos() == null ? pos : result.pos();
        BlockState placedState = result.state() == null ? level.getBlockState(placedPos) : result.state();

        spawnLandingDust(placedPos);
        spawnLandingFogCycle(placedPos);
        level.levelEvent(2001, placedPos, Block.getId(placedState));

        return true;
    }

    private void spawnLandingDust(BlockPos pos) {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }

        String variantPath = variantId != null ? variantId.getPath() : null;
        float[] color = VariantUtils.getVariantColor(variantPath);

        float scale = 0.85f;
        int count = 18;
        double spread = 0.74;
        double ySpread = 0.028;
        double speed = 0.010;

        GroundDustParticleOptions options = new GroundDustParticleOptions(color[0], color[1], color[2], scale);
        serverLevel.sendParticles(options, pos.getX() + 0.5, pos.getY() + 0.02, pos.getZ() + 0.5, count, spread, ySpread, spread, speed);
    }

    private void spawnLandingFogCycle(BlockPos pos) {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }

        GhostlyFogEntity fog = EntityRegistry.GHOSTLY_FOG.get().create(serverLevel, EntitySpawnReason.TRIGGERED);
        if (fog == null) {
            return;
        }

        String variantPath = variantId != null ? variantId.getPath() : null;
        float[] color = VariantUtils.getVariantColor(variantPath);
        int density = 12;
        float scale = 1.10f;

        double x = pos.getX() + 0.5 + (serverLevel.getRandom().nextDouble() - 0.5) * 0.10;
        double y = pos.getY() - 0.06;
        double z = pos.getZ() + 0.5 + (serverLevel.getRandom().nextDouble() - 0.5) * 0.10;

        fog.snapTo(x, y, z, 0f, 0f);
        fog.configure(3, 1.52f + serverLevel.getRandom().nextFloat() * 0.12f, density, -scale, color[0], color[1], color[2]);
        serverLevel.addFreshEntity(fog);
    }

    private void updateChunkTickets() {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }

        ChunkPos center = ChunkPos.containing(blockPosition());
        Set<Long> required = new HashSet<>();

        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                ChunkPos chunk = new ChunkPos(center.x() + dx, center.z() + dz);
                long chunkId = chunk.pack();
                required.add(chunkId);

                if (!ticket.contains(chunkId)) {
                    serverLevel.getChunkSource().addTicketWithRadius(FALLING_GRAVE_TICKET, chunk, 2);
                }
            }
        }

        for (Long chunkId : ticket) {
            if (!required.contains(chunkId)) {
                ChunkPos chunk = ChunkPos.unpack(chunkId);
                serverLevel.getChunkSource().removeTicketWithRadius(FALLING_GRAVE_TICKET, chunk, 2);
            }
        }

        ticket.clear();
        ticket.addAll(required);
    }

    private void getChunkT() {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }

        ChunkPos center = ChunkPos.containing(blockPosition());
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                ChunkPos chunk = new ChunkPos(center.x() + dx, center.z() + dz);
                long chunkId = chunk.pack();
                if (ticket.add(chunkId)) {
                    serverLevel.getChunkSource().addTicketWithRadius(FALLING_GRAVE_TICKET, chunk, 2);
                }
            }
        }
    }

    private boolean isGravePlacedTick(ServerLevel serverLevel) {
        if (graveData == null || graveData.read(KEYS.getId(), UUIDUtil.CODEC).isEmpty()) {
            return false;
        }

        UUID graveId = graveData.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null);
        GraveDataManager manager = GraveDataManager.get(serverLevel);

        BlockPos existingPos = manager.getGravePos(graveId);
        if (existingPos == null) {
            return false;
        }

        serverLevel.getChunk(existingPos.getX() >> 4, existingPos.getZ() >> 4);

        return serverLevel.getBlockEntity(existingPos) instanceof GraveStoneBlockEntity blockEntity && graveId.equals(blockEntity.getGraveData().getGraveId());
    }

    private boolean canPlace(BlockPos current) {
        BlockState atCurrent = level().getBlockState(current);
        if (!atCurrent.isAir() && !atCurrent.canBeReplaced()) {
            return true;
        }

        int minY = level().getMinY();
        for (int offset = 1; offset <= 24; offset++) {
            BlockPos below = current.below(offset);
            if (below.getY() <= minY + 1) {
                return true;
            }
            if (level().getBlockState(below).isSolid()) {
                return true;
            }
        }

        return false;
    }


    private CompoundTag resolvePlacementData() {
        if (!(level() instanceof ServerLevel serverLevel) || graveData == null || !graveData.read(KEYS.getId(), UUIDUtil.CODEC).isPresent() || GravePayloadUtils.hasRecoverablePayload(graveData)) {
            return graveData;
        }

        UUID graveId = graveData.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null);
        CompoundTag managerData = GraveDataManager.get(serverLevel).getGrave(graveId);
        if (!GravePayloadUtils.hasRecoverablePayload(managerData)) {
            return graveData;
        }

        this.graveData = managerData;
        return managerData;
    }

    public void stopRotation() {
        this.rotationSpeed = 0f;
        this.entityData.set(DATA_ROT_SPEED, 0f);
    }

    public float getGraveRotation(float partialTick) {
        float speed = entityData.get(DATA_ROT_SPEED);
        if (speed == 0f) {
            return entityData.get(DATA_ROTATION);
        }

        double renderAge = tickCount + (double) partialTick;
        return (float) ((renderAge * speed) % 360.0);
    }

    public GraveStoneLevels getGraveLevel() {
        int ordinal = entityData.get(DATA_LEVEL);
        GraveStoneLevels[] levels = GraveStoneLevels.values();


        if (ordinal >= 0 && ordinal < levels.length) {
            return levels[ordinal];
        }
        return GraveStoneLevels.GRAVESTONE_LEVEL_1;
    }

    public Direction getFacing() {
        return Direction.from2DDataValue(entityData.get(DATA_FACING));
    }


    @Nullable
    public Identifier getVariantId() {
        String variantStr = entityData.get(DATA_VARIANT);
        if (!variantStr.isEmpty()) {
            return Identifier.tryParse(variantStr);
        }
        return variantId;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        input.read(KEYS.getGraveData(), CompoundTag.CODEC).ifPresent(tag -> this.graveData = tag);

        this.ownerUUID = input.read(KEYS.getOwnerUuid(), UUIDUtil.CODEC).orElse(null);
        this.ownerName = input.getString(KEYS.getOwnerName()).orElse(null);
        this.graveLevel = input.read(KEYS.getGraveLevel(), GraveStoneLevels.CODEC).orElse(GraveStoneLevels.GRAVESTONE_LEVEL_1);
        this.facing = Direction.from2DDataValue(input.getIntOr(KEYS.getFacing(), Direction.NORTH.get2DDataValue()));
        this.rotationSpeed = input.getFloatOr(KEYS.getRotationSpeed(), 0f);
        this.lifetime = input.getIntOr(KEYS.getLifetime(), 0);
        this.voidRecovery = input.getBooleanOr(KEYS.getVoidRecovery(), false);

        input.getString(KEYS.getVariantId()).ifPresent(id -> {
            this.variantId = Identifier.tryParse(id);
            entityData.set(DATA_VARIANT, id);
        });

        entityData.set(DATA_LEVEL, graveLevel.ordinal());
        entityData.set(DATA_ROTATION, input.getFloatOr(KEYS.getRotation(), 0f));
        entityData.set(DATA_FACING, this.facing.get2DDataValue());
        entityData.set(DATA_ROT_SPEED, this.rotationSpeed);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        if (graveData != null) {
            output.store(KEYS.getGraveData(), CompoundTag.CODEC, graveData);
        }
        if (ownerUUID != null) {
            output.store(KEYS.getOwnerUuid(), UUIDUtil.CODEC, ownerUUID);
        }
        if (ownerName != null) {
            output.putString(KEYS.getOwnerName(), ownerName);
        }
        output.putString(KEYS.getGraveLevel(), graveLevel.getSerializedName());
        output.putInt(KEYS.getFacing(), facing.get2DDataValue());
        output.putFloat(KEYS.getRotationSpeed(), rotationSpeed);
        output.putInt(KEYS.getLifetime(), lifetime);
        output.putBoolean(KEYS.getVoidRecovery(), voidRecovery);
        output.putFloat(KEYS.getRotation(), entityData.get(DATA_ROTATION));

        if (variantId != null) {
            output.putString(KEYS.getVariantId(), variantId.toString());
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
