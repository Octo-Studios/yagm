package it.hurts.sskirillss.yagm.data.gravedata;

import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.resources.Identifier;
import it.hurts.sskirillss.yagm.YAGMCommon;
import com.mojang.serialization.Codec;
import net.minecraft.core.UUIDUtil;
import it.hurts.sskirillss.yagm.nbt.keys.NbtKeys;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class GraveDataManager extends SavedData {

    private static final NbtKeys KEYS = NbtKeys.INSTANCE;

    private final Map<UUID, CompoundTag> graves = new HashMap<>();
    private final Set<UUID> restoreKeyConsumed = new HashSet<>();

    public void addGrave(CompoundTag graveData) {

        if (!graveData.read(KEYS.getId(), UUIDUtil.CODEC).isPresent()) return;

        UUID graveId = graveData.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null);
        graves.put(graveId, graveData.copy());

        restoreKeyConsumed.remove(graveId);

        setDirty();
    }

    public void removeGrave(UUID graveId) {
        if (graveId != null && graves.remove(graveId) != null) setDirty();
    }

    public boolean hasGrave(UUID graveId) {
        return graveId != null && graves.containsKey(graveId);
    }

    public CompoundTag getGrave(UUID graveId) {
        if (graveId == null) {
            return null;
        }

        CompoundTag data = graves.get(graveId);
        return data == null ? null : data.copy();
    }

    public void markRestoreKeyConsumed(UUID graveId) {
        if (graveId != null && restoreKeyConsumed.add(graveId)) {
            setDirty();
        }
    }

    public boolean isRestoreKeyConsumed(UUID graveId) {
        return graveId != null && restoreKeyConsumed.contains(graveId);
    }

    public void setGravePos(UUID graveId, BlockPos pos) {
        if (graveId == null || pos == null) {
            return;
        }

        CompoundTag graveData = graves.get(graveId);
        if (graveData == null) {
            return;
        }

        graveData.putLong("BlockPos", pos.asLong());
        setDirty();
    }

    public BlockPos getGravePos(UUID graveId) {
        if (graveId == null) {
            return null;
        }

        CompoundTag graveData = graves.get(graveId);
        if (graveData == null || !graveData.contains("BlockPos")) {
            return null;
        }

        return BlockPos.of(graveData.getLongOr("BlockPos", 0L));
    }

    public static final Codec<GraveDataManager> CODEC = CompoundTag.CODEC.xmap(GraveDataManager::load, GraveDataManager::saveTag);

    public static final SavedDataType<GraveDataManager> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(YAGMCommon.MODID, "graves"), GraveDataManager::new, CODEC, null);

    public CompoundTag saveTag() {
        CompoundTag tag = new CompoundTag();

        ListTag list = new ListTag();
        graves.values().forEach(grave -> list.add(grave.copy()));

        tag.put(KEYS.getGraves(), list);

        ListTag consumed = new ListTag();
        for (UUID graveId : restoreKeyConsumed) {
            consumed.add(StringTag.valueOf(graveId.toString()));
        }
        tag.put("RestoreKeyConsumed", consumed);
        return tag;
    }

    private static GraveDataManager load(CompoundTag tag) {
        GraveDataManager data = new GraveDataManager();
        if (tag.contains(KEYS.getGraves())) {
            ListTag list = tag.getListOrEmpty(KEYS.getGraves());
            for (int i = 0; i < list.size(); i++) {
                CompoundTag graveTag = list.getCompoundOrEmpty(i);
                if (graveTag.read(KEYS.getId(), UUIDUtil.CODEC).isPresent()) {
                    data.graves.put(graveTag.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null), graveTag.copy());
                } else if (graveTag.read(KEYS.getPlayerId(), UUIDUtil.CODEC).isPresent()) {
                    UUID id = UUID.randomUUID();
                    graveTag.store(KEYS.getId(), UUIDUtil.CODEC, id);
                    data.graves.put(id, graveTag.copy());
                }
            }
        }

        if (tag.contains("RestoreKeyConsumed")) {
            ListTag consumed = tag.getListOrEmpty("RestoreKeyConsumed");
            for (int i = 0; i < consumed.size(); i++) {
                try {
                    data.restoreKeyConsumed.add(UUID.fromString(consumed.getStringOr(i, "")));
                } catch (IllegalArgumentException ignored) {}
            }
        }
        return data;
    }

    public static GraveDataManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }
}
