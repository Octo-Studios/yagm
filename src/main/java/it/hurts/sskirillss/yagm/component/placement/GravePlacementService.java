package it.hurts.sskirillss.yagm.component.placement;

import net.minecraft.core.UUIDUtil;
import it.hurts.sskirillss.yagm.api.compat.placement.GravePlacementLoader;
import it.hurts.sskirillss.yagm.api.variant.IGraveVariant;
import it.hurts.sskirillss.yagm.api.variant.registry.GraveVariantRegistry;
import it.hurts.sskirillss.yagm.block.entity.GraveStoneBlockEntity;
import it.hurts.sskirillss.yagm.component.level.GraveStoneLevels;
import it.hurts.sskirillss.yagm.data.gravedata.GraveDataManager;
import it.hurts.sskirillss.yagm.init.ConfigRegistry;
import it.hurts.sskirillss.yagm.structure.cemetery.CemeteryManager;
import it.hurts.sskirillss.yagm.util.ContainerUtils;
import it.hurts.sskirillss.yagm.nbt.keys.NbtKeys;
import it.hurts.sskirillss.yagm.util.PlaceableUtils;
import it.hurts.sskirillss.yagm.util.VariantUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class GravePlacementService {
    private static final NbtKeys KEYS = NbtKeys.INSTANCE;

    public static boolean placeImmediate(ServerLevel level, BlockPos pos, CompoundTag graveData, GraveStoneLevels graveLevel, UUID ownerUUID, String ownerName, Direction facing, boolean strictPlacement, boolean recovery) {
        Identifier variantId = getVariantId(level, pos, graveData);

        BlockState graveState = createState(VariantUtils.getVariantId(variantId != null ? variantId.toString() : null, graveLevel), level, pos, facing);

        BlockPos placedPos = null;

        var supportRequired = recovery && !ConfigRegistry.CONFIG.isCreateSupportBlock() && !PlaceableUtils.isSupportedFallingPosition(level, pos, PlaceableUtils.getGraveHeight(graveLevel));

        if (!supportRequired) {
            placedPos = placeDirectly(level, pos, graveState, strictPlacement, recovery);
        }

        if (placedPos == null) {
            placedPos = PlaceableUtils.placeGraveWithSupport(level, pos, graveState, ConfigRegistry.CONFIG.getSupportSearchRadius());
        }

        if (placedPos == null) {
            dropUnplacedGrave(level, pos, graveData);
            return false;
        }

        finishPlacement(level, placedPos, graveData, graveLevel, ownerUUID, ownerName, variantId, recovery, false);

        return true;
    }

    @Nullable
    private static BlockPos placeDirectly(ServerLevel level, BlockPos pos, BlockState graveState, boolean strictPlacement, boolean recovery) {
        BlockPos placedPos = null;

        if (strictPlacement) {
            if (PlaceableUtils.placeGraveExact(level, pos, graveState)) {
                placedPos = pos.immutable();
            }
        } else if (PlaceableUtils.placeGraveExact(level, pos, graveState)) {
            placedPos = pos.immutable();
        } else {
            placedPos = PlaceableUtils.placeandGetPos(level, pos, graveState);
        }

        if (placedPos == null && !strictPlacement && recovery && ConfigRegistry.CONFIG.isCreateSupportBlock()) {
            var supportTopPos = new BlockPos(pos.getX(), level.getMinY() + 1, pos.getZ());

            if (!supportTopPos.equals( pos) && PlaceableUtils.placeGraveExact(level, supportTopPos, graveState)) {
                placedPos = supportTopPos.immutable();
            } else if (!supportTopPos.equals(pos)) {
                placedPos = PlaceableUtils.placeandGetPos(level, supportTopPos, graveState);
            }
        }

        return placedPos;
    }

    public static GravePlacementResult placeFalling(ServerLevel level, BlockPos pos, CompoundTag graveData, GraveStoneLevels graveLevel, UUID ownerUUID, String ownerName, Direction facing, @Nullable Identifier variantId, boolean voidRecovery) {
        if (isSameGraveAlreadyPlaced(level, pos, graveData)) {
            return GravePlacementResult.placed(pos, level.getBlockState(pos));
        }

        BlockState graveState = createState(VariantUtils.getVariantId(variantId != null ? variantId.toString() : null, graveLevel), level, pos, facing);

        BlockPos placedPos = PlaceableUtils.placeFallingGraveExact(level, pos, graveState) ? pos.immutable() : null;

        if (placedPos == null) {
            return GravePlacementResult.failed();
        }

        finishPlacement(level, placedPos, graveData, graveLevel, ownerUUID, ownerName, variantId, voidRecovery, true);

        return GravePlacementResult.placed(placedPos, graveState);
    }

    public static GravePlacementResult placeFallingWithSupport(ServerLevel level, BlockPos pos, CompoundTag graveData, GraveStoneLevels graveLevel, UUID ownerUUID, String ownerName, Direction facing, @Nullable Identifier variantId, boolean voidRecovery) {
        var graveState = createState(VariantUtils.getVariantId(variantId != null ? variantId.toString() : null, graveLevel), level, pos, facing);

        var placedPos = PlaceableUtils.placeGraveWithSupport(level, pos, graveState, ConfigRegistry.CONFIG.getSupportSearchRadius());

        if (placedPos == null) {
            return GravePlacementResult.failed();
        }

        finishPlacement(level, placedPos, graveData, graveLevel, ownerUUID, ownerName, variantId, voidRecovery, true);

        return GravePlacementResult.placed(placedPos, graveState);
    }

    public static void dropUnplacedGrave(ServerLevel level, BlockPos pos, CompoundTag graveData) {
        ContainerUtils.dropFullGrave(level, pos, graveData);

        if (graveData.read(KEYS.getId(), UUIDUtil.CODEC).isPresent()) {
            GraveDataManager.get(level).removeGrave(graveData.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null));
        }
    }

    @Nullable
    private static Identifier getVariantId(ServerLevel level, BlockPos pos, CompoundTag graveData) {
        Identifier variantId = null;

        if (graveData.contains(KEYS.getVariantId())) {
            variantId = Identifier.tryParse(graveData.getStringOr(KEYS.getVariantId(), null));
        }

        if (variantId == null) {
            IGraveVariant variant = GraveVariantRegistry.getFor(level, pos);

            if (variant != null && variant.getId() != null) {
                variantId = variant.getId();
                graveData.putString(KEYS.getVariantId(), variantId.toString());
            }
        }

        return variantId;
    }

    private static BlockState createState(Block graveBlock, ServerLevel level, BlockPos pos, Direction facing) {
        return graveBlock.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, GravePlacementLoader.getPlacementFacing(level, pos, facing)).setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(pos).isSourceOfType(Fluids.WATER));
    }

    private static void finishPlacement(ServerLevel level, BlockPos pos, CompoundTag graveData, GraveStoneLevels graveLevel, UUID ownerUUID, String ownerName, @Nullable Identifier variantId, boolean recovery, boolean addCemetery) {
        if (level.getBlockEntity(pos) instanceof GraveStoneBlockEntity blockEntity) {

            blockEntity.loadGraveData(graveData, level.registryAccess());

            blockEntity.setVoidRecovery(recovery);
            blockEntity.initializeGrave(ownerUUID, ownerName, System.currentTimeMillis(), null, null, graveLevel);

            if (variantId != null) {
                blockEntity.setVariant(GraveVariantRegistry.get(variantId));
            }

            if (addCemetery && !blockEntity.isDecorative()) {
                CemeteryManager.getInstance().addGrave(level.dimension(), pos);
            }
        }

        if (graveData.read(KEYS.getId(), UUIDUtil.CODEC).isPresent()) {
            GraveDataManager.get(level).setGravePos(graveData.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null), pos);
        }
    }

    private static boolean isSameGraveAlreadyPlaced(ServerLevel level, BlockPos pos, CompoundTag graveData) {
        return graveData != null && graveData.read(KEYS.getId(), UUIDUtil.CODEC).isPresent() && level.getBlockEntity(pos) instanceof GraveStoneBlockEntity existing && graveData.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null).equals(existing.getGraveData().getGraveId());
    }
}
