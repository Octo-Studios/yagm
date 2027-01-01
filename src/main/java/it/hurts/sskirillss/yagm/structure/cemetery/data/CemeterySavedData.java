package it.hurts.sskirillss.yagm.structure.cemetery.data;

import com.mojang.serialization.Codec;
import it.hurts.sskirillss.yagm.YAGMCommon;
import it.hurts.sskirillss.yagm.structure.cemetery.CemeteryManager;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class CemeterySavedData extends SavedData {

    public static final Codec<CemeterySavedData> CODEC = CompoundTag.CODEC.xmap(CemeterySavedData::load, CemeterySavedData::saveTag);

    public static final SavedDataType<CemeterySavedData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(YAGMCommon.MODID, "cemeteries"), CemeterySavedData::new, CODEC, null);

    public CemeterySavedData() {}

    private static CemeterySavedData load(CompoundTag tag) {
        CemeterySavedData data = new CemeterySavedData();

        CemeteryManager.getInstance().load(tag.getCompoundOrEmpty("data"), key -> {
            Identifier loc = Identifier.tryParse(key);
            return loc != null ? ResourceKey.create(Registries.DIMENSION, loc) : null;
        });

        return data;
    }

    public CompoundTag saveTag() {
        CompoundTag tag = new CompoundTag();
        tag.put("data", CemeteryManager.getInstance().save());

        return tag;
    }

    public static CemeterySavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public static void markDirty(ServerLevel level) {
        get(level).setDirty();
    }
}
