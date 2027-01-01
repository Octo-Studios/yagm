package it.hurts.sskirillss.yagm.block.entity;

import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.core.UUIDUtil;
import it.hurts.sskirillss.yagm.api.variant.IGraveVariant;
import it.hurts.sskirillss.yagm.api.variant.registry.GraveVariantRegistry;
import it.hurts.sskirillss.yagm.component.level.GraveStoneLevels;
import it.hurts.sskirillss.yagm.component.type.GraveVariantTypes;
import it.hurts.sskirillss.yagm.data.gravedata.GraveData;
import it.hurts.sskirillss.yagm.data.gravedata.GraveDataManager;
import it.hurts.sskirillss.yagm.init.BlockEntityRegistry;
import it.hurts.sskirillss.yagm.init.ConfigRegistry;
import it.hurts.sskirillss.yagm.structure.cemetery.CemeteryManager;
import it.hurts.sskirillss.yagm.structure.cemetery.data.CemeterySavedData;
import it.hurts.sskirillss.yagm.util.ContainerUtils;
import it.hurts.sskirillss.yagm.util.GravePayloadUtils;
import it.hurts.sskirillss.yagm.nbt.keys.NbtKeys;
import it.hurts.sskirillss.yagm.util.VariantUtils;
import lombok.Getter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@SuppressWarnings("all")
public class GraveStoneBlockEntity extends BlockEntity {
    private static final NbtKeys KEYS = NbtKeys.INSTANCE;

    private boolean silkTouchPickup = false;
    private boolean voidRecovery = false;
    private boolean cleaned = false;

    private static final Map<String, GraveStoneLevels> LEVEL_PATTERNS = new LinkedHashMap<>();

    static {
        LEVEL_PATTERNS.put("tier_4", GraveStoneLevels.GRAVESTONE_LEVEL_4);
        LEVEL_PATTERNS.put("tier_3", GraveStoneLevels.GRAVESTONE_LEVEL_3);
        LEVEL_PATTERNS.put("tier_2", GraveStoneLevels.GRAVESTONE_LEVEL_2);
        LEVEL_PATTERNS.put("tier_1", GraveStoneLevels.GRAVESTONE_LEVEL_1);
    }

    @Getter
    private GraveData graveData = new GraveData();

    private CompoundTag inventoryData = new CompoundTag();
    private boolean suppressDropsOnRemove = false;

    public void setSuppressDropsOnRemove(boolean suppress) {
        this.suppressDropsOnRemove = suppress;
    }

    public void setVoidRecovery(boolean voidRecovery) {
        this.voidRecovery = voidRecovery;
        setChanged();
    }

    public boolean isVoidRecovery() {
        return voidRecovery;
    }

    public GraveStoneBlockEntity(BlockPos pos, BlockState state) {
        super(BlockEntityRegistry.GRAVE_STONE.get(), pos, state);
    }

    public GraveStoneLevels getGraveLevel() {
        String path = getBlockPath();
        if (path != null) {
            GraveStoneLevels levels = LevelFromPath(path);
            if (levels != null) {
                return levels;
            }
        }

        return graveData.getGraveLevel();
    }

    public boolean isDecorative() {
        return graveData.isDecorative();
    }

    @Nullable
    public IGraveVariant getVariant() {
        Identifier variantId = resolveVariantId();
        if (variantId == null) {
            return GraveVariantRegistry.getDefaultVariant();
        }

        IGraveVariant variant = GraveVariantRegistry.get(variantId);
        if (variant != null) {
            return variant;
        }

        return GraveVariantRegistry.getDefaultVariant();
    }

    public void setVariant(@Nullable IGraveVariant variant) {
        if (variant != null) {
            graveData.setVariantId(variant.getId());
        } else {
            graveData.setVariantId(null);
        }

        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 3);
        }
    }

    public void initializeGrave(UUID playerUUID, String playerName, long deathTime, @Nullable Component deathCause, @Nullable String testament, GraveStoneLevels graveLevel) {
        graveData.init(playerUUID, playerName, deathTime, deathCause, testament, graveLevel);
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 3);
        }
    }

    public void loadGraveData(CompoundTag data, HolderLookup.Provider provider) {
        if (data.read(KEYS.getPlayerId(), UUIDUtil.CODEC).isPresent()) {
            graveData.setOwnerUUID(data.read(KEYS.getPlayerId(), UUIDUtil.CODEC).orElse(null));
        }

        if (data.contains(KEYS.getPlayerName())) {
            graveData.setOwnerName(data.getStringOr(KEYS.getPlayerName(), null));
        }

        if (data.read(KEYS.getId(), UUIDUtil.CODEC).isPresent()) {
            graveData.setGraveId(data.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null));
        }

        graveData.setDeathTime(data.getLongOr(KEYS.getDeathTime(), 0L));

        if (data.contains(KEYS.getDeathCause())) {
            graveData.setDeathCause(data.read(KEYS.getDeathCause(), ComponentSerialization.CODEC)
                    .orElseGet(() -> Component.literal(data.getStringOr(KEYS.getDeathCause(), ""))));
        } else {
            graveData.setDeathCause(null);
        }

        if (data.contains(KEYS.getTestament())) {
            graveData.setTestament(data.getStringOr(KEYS.getTestament(), null));
        } else {
            graveData.setTestament(null);
        }

        if (data.contains(KEYS.getVariantId())) {
            graveData.setVariantId(Identifier.tryParse(data.getStringOr(KEYS.getVariantId(), null)));
        } else {
            graveData.setVariantId(null);
        }

        this.inventoryData = GravePayloadUtils.copyRecoverablePayload(data);
        setChanged();
    }

    public boolean canBeAccessedBy(Player player) {
        var config = ConfigRegistry.CONFIG;

        if (!config.isOwnerOnlyAccess() || isDecorative() || player.isCreative() || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER) || player.getUUID().equals(graveData.getOwnerUUID())) {
            return true;
        }

        var duration = config.getOwnerOnlyDurationSeconds();

        return duration > 0 && System.currentTimeMillis() - graveData.getDeathTime() >= duration * 1000L;
    }

    public void giveInventoryToPlayer(ServerPlayer player) {
        if (wasRestoredByKey()) {
            consumeByRestoreKey();
            return;
        }

        if (player == null || inventoryData == null || inventoryData.isEmpty()) {
            removeFromGraveManager();
            return;
        }

        ContainerUtils.restoreFullGrave(player, inventoryData, getBlockPos());
        this.inventoryData = new CompoundTag();
        syncToClient();

        removeFromGraveManager();
    }

    public void dropItems(Level level, BlockPos pos) {
        if (suppressDropsOnRemove) return;
        if (wasRestoredByKey()) {
            consumeByRestoreKey();
            return;
        }

        if (inventoryData != null && !inventoryData.isEmpty()) {
            ContainerUtils.dropFullGrave(level, pos, inventoryData);
            this.inventoryData = new CompoundTag();
        }

        removeFromGraveManager();
    }

    private boolean wasRestoredByKey() {
        return level instanceof ServerLevel serverLevel && GraveDataManager.get(serverLevel).isRestoreKeyConsumed(graveData.getGraveId());
    }

    public void consumeByRestoreKey() {
        this.inventoryData = new CompoundTag();
        syncToClient();
        removeFromGraveManager();
    }

    private void syncToClient() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 3);
        }
    }

    public CompoundTag getItemData() {
        CompoundTag tag = new CompoundTag();

        if (graveData.getOwnerUUID() != null) {
            tag.store(KEYS.getPlayerId(), UUIDUtil.CODEC, graveData.getOwnerUUID());
        }
        if (graveData.getOwnerName() != null) {
            tag.putString(KEYS.getPlayerName(), graveData.getOwnerName());
        }
        if (graveData.getGraveId() != null) {
            tag.store(KEYS.getId(), UUIDUtil.CODEC, graveData.getGraveId());
        }

        tag.putLong(KEYS.getDeathTime(), graveData.getDeathTime());

        if (graveData.getTestament() != null && !graveData.getTestament().isEmpty()) {
            tag.putString(KEYS.getTestament(), graveData.getTestament());
        }
        if (graveData.getVariantId() != null) {
            tag.putString(KEYS.getVariantId(), graveData.getVariantId().toString());
        }
        if (inventoryData != null) {
            tag.merge(inventoryData);
        }

        return tag;
    }

    public CompoundTag getBlockItemData(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        graveData.save(tag, provider);
        if (inventoryData != null && !inventoryData.isEmpty()) {
            tag.put(KEYS.getInventoryData(), inventoryData.copy());
        }
        return tag;
    }

    public void loadFromBlockItemData(CompoundTag tag, HolderLookup.Provider provider) {
        if (tag.contains(KEYS.getOwnerUuid()) || tag.contains(KEYS.getGraveId())) {
            this.graveData = GraveData.load(tag, provider);
            this.inventoryData = tag.contains(KEYS.getInventoryData()) ? tag.getCompoundOrEmpty(KEYS.getInventoryData()).copy() : new CompoundTag();
        } else if (tag.contains(KEYS.getInventoryData())) {
            loadGraveData(tag.getCompoundOrEmpty(KEYS.getInventoryData()), provider);
        }
        setChanged();
    }


    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);

        if (inventoryData != null) {
            output.store(KEYS.getInventoryData(), CompoundTag.CODEC, inventoryData.copy());
        }
        output.putBoolean(KEYS.getVoidRecovery(), voidRecovery);

        storeGraveData(output);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);

        this.voidRecovery = input.getBooleanOr(KEYS.getVoidRecovery(), false);
        this.inventoryData = input.read(KEYS.getInventoryData(), CompoundTag.CODEC).map(CompoundTag::copy).orElseGet(CompoundTag::new);

        loadGraveDataFromInput(input);
        setChanged();
    }

    private void storeGraveData(ValueOutput output) {
        if (graveData.getOwnerUUID() != null) {
            output.store(KEYS.getOwnerUuid(), UUIDUtil.CODEC, graveData.getOwnerUUID());
        }
        if (graveData.getOwnerName() != null) {
            output.putString(KEYS.getOwnerName(), graveData.getOwnerName());
        }
        if (graveData.getGraveId() != null) {
            output.store(KEYS.getGraveId(), UUIDUtil.CODEC, graveData.getGraveId());
        }

        output.putLong(KEYS.getDeathTime(), graveData.getDeathTime());

        if (graveData.getDeathCause() != null) {
            output.store(KEYS.getDeathCause(), ComponentSerialization.CODEC, graveData.getDeathCause());
        }
        if (graveData.getTestament() != null) {
            output.putString(KEYS.getTestament(), graveData.getTestament());
        }
        if (graveData.getGraveLevel() != null) {
            output.store(KEYS.getGraveLevel(), GraveStoneLevels.CODEC, graveData.getGraveLevel());
        }
        if (graveData.getVariantId() != null) {
            output.putString(KEYS.getVariantId(), graveData.getVariantId().toString());
        }
    }

    private void loadGraveDataFromInput(ValueInput input) {
        graveData.setOwnerUUID(input.read(KEYS.getOwnerUuid(), UUIDUtil.CODEC).orElse(null));
        graveData.setOwnerName(input.getString(KEYS.getOwnerName()).orElse(null));
        graveData.setGraveId(input.read(KEYS.getGraveId(), UUIDUtil.CODEC).orElse(null));
        graveData.setDeathTime(input.getLongOr(KEYS.getDeathTime(), 0L));
        graveData.setDeathCause(input.read(KEYS.getDeathCause(), ComponentSerialization.CODEC).orElse(null));
        graveData.setTestament(input.getString(KEYS.getTestament()).orElse(null));
        graveData.setGraveLevel(input.read(KEYS.getGraveLevel(), GraveStoneLevels.CODEC).orElse(GraveStoneLevels.GRAVESTONE_LEVEL_1));
        graveData.setVariantId(input.getString(KEYS.getVariantId()).map(Identifier::tryParse).orElse(null));
    }

    public CompoundTag getInventoryData() {
        return inventoryData;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(KEYS.getSync(), true);
        graveData.save(tag, registries);
        if (inventoryData != null && !inventoryData.isEmpty()) {
            tag.put(KEYS.getInventoryData(), inventoryData.copy());
        }
        return tag;
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Nullable
    private String getBlockPath() {
        if (level == null) {
            return null;
        }

        Identifier key = BuiltInRegistries.BLOCK.getKey(level.getBlockState(getBlockPos()).getBlock());

        if (key == null) {
            return null;
        }

        return key.getPath();
    }

    @Nullable
    private GraveStoneLevels LevelFromPath(String path) {
        for (var entry : LEVEL_PATTERNS.entrySet()) {
            if (path.contains(entry.getKey())) {
                return entry.getValue();
            }
        }

        return null;
    }

    @Nullable
    private Identifier VariantIdFromPath(String path) {
        for (var entry : VariantUtils.VARIANT_PREFIXES.entrySet()) {
            if (path.startsWith(entry.getKey())) {
                return entry.getValue();
            }
        }

        if (path.contains("grave_tier_")) {
            return GraveVariantTypes.DEFAULT.getResourceLocation();
        }

        return null;
    }

    @Nullable
    private Identifier resolveVariantId() {
        Identifier variantId = graveData.getVariantId();
        if (variantId != null) {
            return variantId;
        }

        String path = getBlockPath();
        if (path == null) {
            return null;
        }

        Identifier fromPath = VariantIdFromPath(path);
        if (fromPath != null) {
            graveData.setVariantId(fromPath);
        }

        return fromPath;
    }

    private void removeFromGraveManager() {
        if (cleaned) {
            return;
        }

        cleaned = true;

        UUID graveId = graveData.getGraveId();
        if (level instanceof ServerLevel serverLevel && graveId != null) {
            GraveDataManager.get(serverLevel).removeGrave(graveId);
            CemeteryManager.getInstance().removeGrave(serverLevel.dimension(), getBlockPos());
            CemeterySavedData.markDirty(serverLevel);
        }
    }
}
