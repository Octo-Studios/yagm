package it.hurts.sskirillss.yagm.data.gravedata;

import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.resources.Identifier;
import it.hurts.sskirillss.yagm.YAGMCommon;
import com.mojang.serialization.Codec;
import net.minecraft.core.UUIDUtil;
import it.hurts.sskirillss.yagm.nbt.keys.NbtKeys;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class GraveSaveManager {
    private static final NbtKeys KEYS = NbtKeys.INSTANCE;

    private static final Comparator<CompoundTag> SAVE_ASCENDING = Comparator.comparingLong(GraveSaveManager::extractSortTime);

    public static String formatTime(CompoundTag saveData) {
        long time = saveData.getLongOr(KEYS.getSaveTime(), 0L);

        if (time <= 0) {
            time = saveData.getLongOr(KEYS.getDeathTime(), 0L);
        }

        return DateTimeFormatter.ofPattern("yyyy:MM:dd-HH:mm:ss").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(time));
    }

    public static void save(ServerLevel level, UUID uuid, long deathTimeMillis, CompoundTag graveData) {
        if (uuid == null || graveData == null || graveData.isEmpty()) {
            return;
        }

        CompoundTag copy = graveData.copy();

        if (!copy.read(KEYS.getId(), UUIDUtil.CODEC).isPresent()) {
            copy.store(KEYS.getId(), UUIDUtil.CODEC, UUID.randomUUID());
        }

        copy.putLong(KEYS.getSaveTime(), deathTimeMillis);
        copy.putLong(KEYS.getDeathTime(), deathTimeMillis);

        GraveSavesData data = get(level);

        data.addSave(uuid, copy);

        data.setDirty();
    }

    @Nullable
    public static CompoundTag load(ServerLevel level, UUID uuid, String selector) {
        List<CompoundTag> saves = listSaves(level, uuid);
        if (saves.isEmpty()) {
            return null;
        }

        for (CompoundTag save : saves) {
            if (matchesFormattedTime(save, selector)) {
                return save.copy();
            }
        }

        try {
            int index = Integer.parseInt(selector);
            if (index >= 1 && index <= saves.size()) {
                return saves.get(index - 1).copy();
            }
            return null;
        } catch (NumberFormatException ignored) {}

        UUID saveId;

        try {
            saveId = UUID.fromString(selector);
        } catch (IllegalArgumentException ignored) {
            return null;
        }

        for (CompoundTag save : saves) {
            if (save.read(KEYS.getId(), UUIDUtil.CODEC).isPresent() && save.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null).equals(saveId)) {
                return save.copy();
            }
        }

        return null;
    }

    public static boolean matchesFormattedTime(CompoundTag saveData, String selector) {
        return formatTime(saveData).equals(selector);
    }

    public static List<CompoundTag> listSaves(ServerLevel level, UUID uuid) {
        GraveSavesData data = get(level);
        return data.getSaves(uuid).stream().map(CompoundTag::copy).toList();
    }

    @Nullable
    public static CompoundTag consumeLatestRestoreSave(ServerLevel level, UUID uuid) {
        GraveSavesData data = get(level);
        CompoundTag save = data.consumeLatestRestoreSave(uuid);
        if (save != null) {
            data.setDirty();
        }
        return save;
    }

    @Nullable
    public static CompoundTag peekLatestRestoreSave(ServerLevel level, UUID uuid) {
        return get(level).peekLatestRestoreSave(uuid);
    }

    private static GraveSavesData get(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();

        return overworld.getDataStorage().computeIfAbsent(GraveSavesData.TYPE);
    }

    private static long extractSortTime(CompoundTag saveData) {
        long saveTime = saveData.getLongOr(KEYS.getSaveTime(), 0L);
        if (saveTime > 0) {
            return saveTime;
        }

        long deathTime = saveData.getLongOr(KEYS.getDeathTime(), 0L);
        return Math.max(deathTime, 0L);
    }

    static class GraveSavesData extends SavedData {

        public static final Codec<GraveSavesData> CODEC = CompoundTag.CODEC.xmap(GraveSavesData::load, GraveSavesData::saveTag);

        public static final SavedDataType<GraveSavesData> TYPE = new SavedDataType<>(
                Identifier.fromNamespaceAndPath(YAGMCommon.MODID, "grave_saves"), GraveSavesData::new, CODEC, null);

        private final Map<UUID, List<CompoundTag>> savesByPlayer = new HashMap<>();
        private final Map<UUID, String> LATEST_MARK = new HashMap<>();
        private final Map<UUID, Long> LATEST_SORT = new HashMap<>();

        public void addSave(UUID playerId, CompoundTag saveData) {
            List<CompoundTag> saves = savesByPlayer.computeIfAbsent(playerId, ignored -> new ArrayList<>());
            saves.add(saveData.copy());
            saves.sort(SAVE_ASCENDING);
        }

        public List<CompoundTag> getSaves(UUID playerId) {
            List<CompoundTag> saves = savesByPlayer.get(playerId);

            if (saves == null || saves.isEmpty()) {
                return List.of();
            }

            return saves;
        }

        @Nullable
        public CompoundTag consumeLatestRestoreSave(UUID playerId) {
            List<CompoundTag> saves = savesByPlayer.get(playerId);

            if (saves == null || saves.isEmpty()) {
                return null;
            }

            CompoundTag latest = saves.getLast();
            String latestMarker = createMarker(latest);

            long latestSortTime = extractSortTime(latest);

            String consumedMarker = LATEST_MARK.get(playerId);

            long consumedSortTime = LATEST_SORT.getOrDefault(playerId, -1L);

            if (latestMarker.equals(consumedMarker) || latestSortTime < consumedSortTime) {
                return null;
            }

            LATEST_MARK.put(playerId, latestMarker);
            LATEST_SORT.put(playerId, latestSortTime);
            return latest.copy();
        }

        @Nullable
        public CompoundTag peekLatestRestoreSave(UUID playerId) {
            List<CompoundTag> saves = savesByPlayer.get(playerId);

            if (saves == null || saves.isEmpty()) {
                return null;
            }

            CompoundTag latest = saves.getLast();
            String latestMarker = createMarker(latest);
            long latestSortTime = extractSortTime(latest);
            String consumedMarker = LATEST_MARK.get(playerId);
            long consumedSortTime = LATEST_SORT.getOrDefault(playerId, -1L);

            if (latestMarker.equals(consumedMarker) || latestSortTime < consumedSortTime) {
                return null;
            }

            return latest.copy();
        }

        public CompoundTag saveTag() {
            CompoundTag tag = new CompoundTag();
            ListTag players = new ListTag();

            for (Map.Entry<UUID, List<CompoundTag>> entry : savesByPlayer.entrySet()) {

                CompoundTag playerTag = new CompoundTag();
                playerTag.store(KEYS.getPlayer(), UUIDUtil.CODEC, entry.getKey());

                ListTag saves = new ListTag();

                for (CompoundTag saveTag : entry.getValue()) {
                    saves.add(saveTag.copy());
                }

                playerTag.put(KEYS.getSaves(), saves);
                players.add(playerTag);
            }

            tag.put(KEYS.getPlayers(), players);

            ListTag consumed = new ListTag();
            for (Map.Entry<UUID, String> entry : LATEST_MARK.entrySet()) {
                CompoundTag consumedTag = new CompoundTag();
                consumedTag.store(KEYS.getPlayer(), UUIDUtil.CODEC, entry.getKey());
                consumedTag.putString("Marker", entry.getValue());
                consumedTag.putLong("SortTime", LATEST_SORT.getOrDefault(entry.getKey(), parseMarkerSortTime(entry.getValue())));
                consumed.add(consumedTag);
            }

            tag.put("ConsumedLatest", consumed);
            return tag;
        }

        private static GraveSavesData load(CompoundTag tag) {
            GraveSavesData data = new GraveSavesData();

            if (tag.contains(KEYS.getPlayers())) {
                ListTag players = tag.getListOrEmpty(KEYS.getPlayers());
                for (int i = 0; i < players.size(); i++) {
                    CompoundTag playerTag = players.getCompoundOrEmpty(i);
                    if (!playerTag.read(KEYS.getPlayer(), UUIDUtil.CODEC).isPresent() || !playerTag.contains(KEYS.getSaves())) {
                        continue;
                    }

                    UUID playerId = playerTag.read(KEYS.getPlayer(), UUIDUtil.CODEC).orElse(null);

                    ListTag saves = playerTag.getListOrEmpty(KEYS.getSaves());

                    List<CompoundTag> list = new ArrayList<>();

                    for (int j = 0; j < saves.size(); j++) {
                        list.add(saves.getCompoundOrEmpty(j).copy());
                    }

                    list.sort(SAVE_ASCENDING);
                    data.savesByPlayer.put(playerId, list);
                }
            }

            if (tag.contains("ConsumedLatest")) {
                ListTag consumed = tag.getListOrEmpty("ConsumedLatest");

                for (int i = 0; i < consumed.size(); i++) {
                    CompoundTag consumedTag = consumed.getCompoundOrEmpty(i);
                    if (!consumedTag.read(KEYS.getPlayer(), UUIDUtil.CODEC).isPresent() || !consumedTag.contains("Marker")) {
                        continue;
                    }

                    UUID playerId = consumedTag.read(KEYS.getPlayer(), UUIDUtil.CODEC).orElse(null);

                    String marker = consumedTag.getStringOr("Marker", "");

                    data.LATEST_MARK.put(playerId, marker);
                    data.LATEST_SORT.put(playerId, consumedTag.contains("SortTime") ? consumedTag.getLongOr("SortTime", 0L) : parseMarkerSortTime(marker));
                }
            }

            return data;
        }

        private static String createMarker(CompoundTag saveData) {
            long sortTime = extractSortTime(saveData);
            String idPart = saveData.read(KEYS.getId(), UUIDUtil.CODEC).isPresent() ? saveData.read(KEYS.getId(), UUIDUtil.CODEC).orElse(null).toString() : "no-id";
            return sortTime + "|" + idPart;
        }

        private static long parseMarkerSortTime(String marker) {
            if (marker == null || marker.isEmpty()) {
                return -1L;
            }

            int split = marker.indexOf('|');
            String time = split >= 0 ? marker.substring(0, split) : marker;

            try {
                return Long.parseLong(time);
            } catch (NumberFormatException ignored) {
                return -1L;
            }
        }
    }
}
