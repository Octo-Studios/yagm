package it.hurts.sskirillss.yagm.api.compat.backpack;

import net.minecraft.util.Prediction;
import it.hurts.sskirillss.yagm.util.ItemUtils;
import it.hurts.sskirillss.yagm.api.compat.backpack.handlers.IBackpackHandler;
import it.hurts.sskirillss.yagm.nbt.keys.NbtKeys;
import it.hurts.sskirillss.yagm.util.BlacklistUtils;
import lombok.extern.slf4j.Slf4j;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
public final class BackpackLoader {

    private static final Map<String, IBackpackHandler> handlers = new ConcurrentHashMap<>();

    public static void registerHandler(IBackpackHandler handler) {
        if (handler == null) return;

        String modName = requireModName(handler.getModName(), "backpack handler");
        if (handler.isModLoaded()) {
            handlers.put(modName, handler);
            log.info("[YAGM] Registered backpack handler: {}", modName);
        } else {
            log.debug("[YAGM] Skipped unavailable backpack handler: {}", modName);
        }
    }

    public static boolean hasHandler() {
        return !handlers.isEmpty();
    }

    public static Map<String, List<BackpackEntry>> collectBackpacks(ServerPlayer player) {
        Map<String, List<BackpackEntry>> allBackpacks = new HashMap<>();

        for (Map.Entry<String, IBackpackHandler> registeredHandler : handlers.entrySet()) {
            String modName = registeredHandler.getKey();

            IBackpackHandler handler = registeredHandler.getValue();
            var backpacks = copyEntries(modName, handler.collectBackpacks(player)).stream()
                    .filter(backpack -> !BlacklistUtils.isBlacklisted(backpack.stack()))
                    .toList();

            if (!backpacks.isEmpty()) {
                allBackpacks.put(modName, backpacks);
            }
        }

        return allBackpacks;
    }

    public static Map<String, Map<ItemStack, BackpackEntry>> collectBackpackReferences(ServerPlayer player) {
        var backpacks = new HashMap<String, Map<ItemStack, BackpackEntry>>();

        for (var handler : handlers.values()) {
            var slots = handler.collectBackpackReferences(player);
            if (!slots.isEmpty()) {
                backpacks.put(handler.getModName(), slots);
            }
        }

        return backpacks;
    }

    public static void clearBackpacks(ServerPlayer player, Map<String, List<BackpackEntry>> captured) {
        var kept = new HashMap<String, List<BackpackEntry>>();

        for (var handler : handlers.values()) {
            var slots = captured.getOrDefault(handler.getModName(), List.of());
            if (slots.isEmpty()) continue;

            var retained = handler.collectBackpacks(player).stream()
                    .filter(backpack -> slots.stream().noneMatch(slot -> slot.slotKey().equals(backpack.slotKey())))
                    .toList();

            handler.clearBackpacks(player);

            if (!retained.isEmpty()) {
                kept.put(handler.getModName(), retained);
            }
        }

        if (!kept.isEmpty()) {
            restoreBackpacks(player, kept, true, null, null);
        }
    }

    public static CompoundTag saveNBT(Map<String, List<BackpackEntry>> allBackpacks, RegistryAccess registryAccess) {
        CompoundTag root = new CompoundTag();

        for (Map.Entry<String, List<BackpackEntry>> entry : allBackpacks.entrySet()) {

            IBackpackHandler handler = handlers.get(entry.getKey());

            if (handler == null) {
                throw new IllegalStateException("No backpack handler registered for '" + entry.getKey() + "'");
            }

            List<BackpackEntry> backpacks = copyEntries(entry.getKey(), entry.getValue());
            if (backpacks.isEmpty()) {
                continue;
            }

            CompoundTag handlerData = Objects.requireNonNull(handler.saveToNBT(backpacks, registryAccess), "handlerData");

            if (handlerData.isEmpty()) {
                throw new IllegalStateException("Backpack handler '" + entry.getKey() + "' serialized a non-empty snapshot into empty NBT");
            }

            root.put(entry.getKey(), handlerData);
        }

        return root;
    }

    public static Map<String, List<BackpackEntry>> loadNBT(CompoundTag tag, RegistryAccess registryAccess) {
        Map<String, List<BackpackEntry>> allBackpacks = new HashMap<>();

        for (String handlerName : tag.keySet()) {

            IBackpackHandler handler = handlers.get(handlerName);

            CompoundTag handlerData = tag.getCompoundOrEmpty(handlerName);
            List<BackpackEntry> backpacks;

            if (handler != null) {
                backpacks = copyEntries(handlerName, handler.loadFromNBT(handlerData, registryAccess));
            } else {
                backpacks = parseUnknownBackpacks(handlerData, registryAccess);

                if (!backpacks.isEmpty()) {
                    log.warn("[YAGM] No backpack handler for '{}', {} backpacks will use inventory/drop fallback", handlerName, backpacks.size());
                }
            }

            if (!backpacks.isEmpty()) {
                allBackpacks.put(handlerName, backpacks);
            }
        }

        return allBackpacks;
    }

    public static List<ItemStack> parseBackpacks(RegistryAccess registryAccess, CompoundTag data, String handlerName) {
        if (registryAccess == null || data == null || handlerName == null || !data.contains(NbtKeys.INSTANCE.getBackpacks())) {
            return List.of();
        }

        CompoundTag root = data.getCompoundOrEmpty(NbtKeys.INSTANCE.getBackpacks());
        if (!root.contains(handlerName)) {
            return List.of();
        }

        return parseUnknownBackpacks(root.getCompoundOrEmpty(handlerName), registryAccess).stream()
                .map(BackpackEntry::stack)
                .map(ItemStack::copy)
                .toList();
    }

    public static void restoreBackpacks(ServerPlayer player, Map<String, List<BackpackEntry>> allBackpacks, boolean dropIfFull, BlockPos dropPos, Level level) {
        BackpackRestoreContext context = new BackpackRestoreContext(dropIfFull, level, dropPos);

        for (Map.Entry<String, List<BackpackEntry>> entry : allBackpacks.entrySet()) {

            IBackpackHandler handler = handlers.get(entry.getKey());
            List<BackpackEntry> backpacks = copyEntries(entry.getKey(), entry.getValue());

            for (BackpackEntry backpack : backpacks) {
                if (handler == null) {
                    fallback(player, backpack.stack(), context);
                    continue;
                }

                BackpackRestoreResult result = Objects.requireNonNull(handler.restoreBackpack(player, backpack, context), "restoreResult");

                if (!result.restored() && result.remainder().isEmpty()) {
                    throw new IllegalStateException("Backpack handler '" + entry.getKey() + "' did not restore '" + backpack.slotKey() + "' or return a fallback stack");
                }

                if (!result.remainder().isEmpty()) {
                    for (ItemStack stack : result.remainder()) {
                        fallback(player, stack, context);
                    }
                }
            }
        }
    }

    public static void dropBackpacks(Level level, BlockPos pos, Map<String, List<BackpackEntry>> allBackpacks) {
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 0.5;
        double z = pos.getZ() + 0.5;

        for (List<BackpackEntry> backpacks : allBackpacks.values()) {
            for (BackpackEntry backpack : backpacks) {
                if (!backpack.stack().isEmpty()) {
                    Containers.dropItemStack(level, x, y, z, backpack.stack().copy());
                }
            }
        }
    }

    private static List<BackpackEntry> copyEntries(String modName, List<BackpackEntry> entries) {
        if (entries == null) {
            throw new IllegalStateException("Backpack handler '" + modName + "' returned null entries");
        }

        List<BackpackEntry> copied = new ArrayList<>();

        for (BackpackEntry entry : entries) {
            if (entry == null) {
                throw new IllegalStateException("Backpack handler '" + modName + "' returned a null entry");
            }

            if (!entry.stack().isEmpty()) {
                copied.add(entry.copy());
            }
        }

        return List.copyOf(copied);
    }

    private static String requireModName(String modName, String handlerType) {
        if (modName == null || modName.isBlank()) {
            throw new IllegalArgumentException("Cannot register " + handlerType + " without a mod id");
        }

        return modName;
    }

    private static void fallback(ServerPlayer player, ItemStack stack, BackpackRestoreContext context) {
        if (stack.isEmpty()) {
            return;
        }

        ItemStack rem = stack.copy();

        player.getInventory().add(rem);
        if (rem.isEmpty()) {
            return;
        }

        if (!context.dropIfFull()) {
            return;
        }

        if (context.hasDropPosition()) {
            BlockPos dropPos = context.dropPos();
            Containers.dropItemStack(context.level(), dropPos.getX() + 0.5, dropPos.getY() + 0.5, dropPos.getZ() + 0.5, rem);
        } else {
            player.drop(rem, false, Prediction.SERVER_ONLY);
        }
    }

    private static List<BackpackEntry> parseUnknownBackpacks(CompoundTag handlerData, RegistryAccess registryAccess) {
        List<BackpackEntry> backpacks = new ArrayList<>();

        if (!handlerData.contains("Entries")) {
            return backpacks;
        }

        ListTag entries = handlerData.getListOrEmpty("Entries");

        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entryTag = entries.getCompoundOrEmpty(i);
            if (!entryTag.contains("Item")) {
                continue;
            }

            ItemStack stack = ItemUtils.decode(registryAccess, entryTag.get("Item"));

            if (stack.isEmpty()) {
                continue;
            }

            CompoundTag metadata = entryTag.contains("Metadata") ? entryTag.getCompoundOrEmpty("Metadata").copy() : new CompoundTag();

            backpacks.add(new BackpackEntry(entryTag.getStringOr("SlotKey", ""), stack, metadata));
        }

        return backpacks;
    }
}
