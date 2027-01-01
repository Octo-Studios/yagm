package it.hurts.sskirillss.yagm.item;

import net.minecraft.world.entity.EquipmentSlot;
import it.hurts.sskirillss.yagm.block.entity.GraveStoneBlockEntity;
import it.hurts.sskirillss.yagm.data.gravedata.GraveDataManager;
import it.hurts.sskirillss.yagm.data.gravedata.GraveSaveManager;
import it.hurts.sskirillss.yagm.init.ConfigRegistry;
import it.hurts.sskirillss.yagm.network.packet.RestoreKeyActivationPacket;
import it.hurts.sskirillss.yagm.structure.cemetery.CemeteryManager;
import it.hurts.sskirillss.yagm.util.ContainerUtils;
import it.hurts.sskirillss.yagm.nbt.keys.NbtKeys;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.UUIDUtil;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.world.level.Level;

import java.util.UUID;

public class RestoreKey extends Item {

    private static final NbtKeys KEYS = NbtKeys.INSTANCE;

    public RestoreKey(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        super.inventoryTick(stack, level, entity, slot);

        if (!(entity instanceof ServerPlayer serverPlayer)) {
            return;
        }

        boolean available = ConfigRegistry.CONFIG.isRestoreKeyEnabled() && getLastRestorableSave(serverPlayer) != null && !serverPlayer.getCooldowns().isOnCooldown(stack);
        boolean current = isRestoreReady(stack);

        if (current == available) {
            return;
        }

        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (available) {
                tag.putBoolean("YAGMRestoreReady", true);
            } else {
                tag.remove("YAGMRestoreReady");
            }
        });
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return isRestoreReady(stack) || super.isFoil(stack);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand usedHand) {
        ItemStack itemStack = player.getItemInHand(usedHand);

        if (!ConfigRegistry.CONFIG.isRestoreKeyEnabled() || player.getCooldowns().isOnCooldown(itemStack)) {
            return InteractionResult.FAIL;
        }

        if (!isRestoreReady(itemStack)) {
            return InteractionResult.FAIL;
        }

        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.FAIL;
        }

        if (getLastRestorableSave(serverPlayer) == null) {
            return InteractionResult.FAIL;
        }

        player.startUsingItem(usedHand);

        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 30;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (level.isClientSide()) {
            return stack;
        }

        if (!ConfigRegistry.CONFIG.isRestoreKeyEnabled() || !(entity instanceof ServerPlayer serverPlayer)) {
            return stack;
        }

        CompoundTag restorableSave = getLastRestorableSave(serverPlayer);
        if (restorableSave == null) {
            return stack;
        }

        ContainerUtils.restoreFullGrave(serverPlayer, restorableSave);

        CompoundTag consumedSave = GraveSaveManager.consumeLatestRestoreSave(serverPlayer.level(), serverPlayer.getUUID());
        if (consumedSave == null) {
            return stack;
        }

        cleanupSourceGrave(serverPlayer, consumedSave);

        serverPlayer.getCooldowns().addCooldown(stack, 60);


        ServerPlayNetworking.send(serverPlayer, new RestoreKeyActivationPacket(stack.copy()));

        stack.shrink(1);

        return stack;
    }

    private static void cleanupSourceGrave(ServerPlayer serverPlayer, CompoundTag saveData) {
        if (saveData.read(KEYS.getId(), UUIDUtil.CODEC).isEmpty()) {
            return;
        }

        UUID graveId = saveData.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null);

        ServerLevel graveLevel = resolveGraveLevel(serverPlayer, saveData);

        GraveDataManager manager = GraveDataManager.get(graveLevel);
        manager.markRestoreKeyConsumed(graveId);

        BlockPos gravePos = manager.getGravePos(graveId);
        if (gravePos == null) {
            gravePos = findByDeathArea(graveLevel, saveData, graveId);
        }

        if (gravePos == null) {
            manager.removeGrave(graveId);
            return;
        }

        graveLevel.getChunk(gravePos.getX() >> 4, gravePos.getZ() >> 4);

        if (graveLevel.getBlockEntity(gravePos) instanceof GraveStoneBlockEntity blockEntity && graveId.equals(blockEntity.getGraveData().getGraveId())) {
            blockEntity.consumeByRestoreKey();

            graveLevel.destroyBlock(gravePos, false, serverPlayer);
        } else {
            manager.removeGrave(graveId);
        }
    }

    private static ServerLevel resolveGraveLevel(ServerPlayer serverPlayer, CompoundTag saveData) {
        if (saveData.contains(KEYS.getDimension())) {
            Identifier dimId = Identifier.tryParse(saveData.getStringOr(KEYS.getDimension(), ""));

            if (dimId != null) {
                ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION, dimId);
                ServerLevel resolved = serverPlayer.level().getServer().getLevel(dimKey);

                if (resolved != null) {
                    return resolved;
                }
            }
        }

        return serverPlayer.level();
    }

    private static BlockPos findByDeathArea(ServerLevel level, CompoundTag saveData, UUID graveId) {
        if (!saveData.contains(KEYS.getDeathPosX()) || !saveData.contains(KEYS.getDeathPosY()) || !saveData.contains(KEYS.getDeathPosZ())) {
            return null;
        }

        BlockPos center = BlockPos.containing(saveData.getDoubleOr(KEYS.getDeathPosX(), 0d), saveData.getDoubleOr(KEYS.getDeathPosY(), 0d), saveData.getDoubleOr(KEYS.getDeathPosZ(), 0d));

        for (BlockPos pos : CemeteryManager.getInstance().getGravesInRadius(level.dimension(), center, 64)) {
            level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);

            if (level.getBlockEntity(pos) instanceof GraveStoneBlockEntity blockEntity && graveId.equals(blockEntity.getGraveData().getGraveId())) {
                return pos;
            }
        }

        return null;
    }

    private static boolean isRestoreReady(ItemStack stack) {
        CustomData customData = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);

        if (!customData.copyTag().contains("YAGMRestoreReady")) {
            return false;
        }

        return customData.copyTag().getBooleanOr("YAGMRestoreReady", false);
    }

    private static CompoundTag getLastRestorableSave(ServerPlayer serverPlayer) {
        CompoundTag save = GraveSaveManager.peekLatestRestoreSave(serverPlayer.level(), serverPlayer.getUUID());

        if (save == null || save.read(KEYS.getId(), UUIDUtil.CODEC).isEmpty()) {
            return null;
        }

        UUID graveId = save.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null);
        ServerLevel saveLevel = RestoreKey.resolveGraveLevel(serverPlayer, save);
        GraveDataManager manager = GraveDataManager.get(saveLevel);
        if (!manager.hasGrave(graveId)) {
            return null;
        }

        return save;
    }
}
