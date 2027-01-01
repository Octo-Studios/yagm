package it.hurts.sskirillss.yagm.util;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.core.UUIDUtil;
import it.hurts.sskirillss.yagm.api.compat.AccessoryLoader;
import it.hurts.sskirillss.yagm.api.compat.backpack.BackpackEntry;
import it.hurts.sskirillss.yagm.api.compat.backpack.BackpackLoader;
import it.hurts.sskirillss.yagm.init.ConfigRegistry;
import it.hurts.sskirillss.yagm.nbt.keys.NbtKeys;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.UUID;


public class InventoryUtils {

    private static final NbtKeys KEYS = NbtKeys.INSTANCE;

    private static final String[] KEY = {"MainInventory", "ArmorInventory", "OffhandInventory"};

    private static final int[] SIZES = {36, 4, 1};

    /**
     * Vanilla moved the armor and offhand slots out of {@code Inventory} into the entity
     * equipment, so the mod keeps its 41 slot layout (0-35 main, 36-39 armor, 40 offhand)
     * through these helpers.
     */
    public static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};

    public static NonNullList<ItemStack> getMainItems(Player player) {
        return player.getInventory().getNonEquipmentItems();
    }

    public static NonNullList<ItemStack> getArmorItems(Player player) {
        NonNullList<ItemStack> items = NonNullList.withSize(ARMOR_SLOTS.length, ItemStack.EMPTY);

        for (int i = 0; i < ARMOR_SLOTS.length; i++) {
            items.set(i, player.getItemBySlot(ARMOR_SLOTS[i]));
        }

        return items;
    }

    public static NonNullList<ItemStack> getOffhandItems(Player player) {
        NonNullList<ItemStack> items = NonNullList.withSize(SIZES[2], ItemStack.EMPTY);
        items.set(0, player.getItemBySlot(EquipmentSlot.OFFHAND));

        return items;
    }

    public static void applyArmorItems(Player player, NonNullList<ItemStack> items) {
        for (int i = 0; i < ARMOR_SLOTS.length && i < items.size(); i++) {
            player.setItemSlot(ARMOR_SLOTS[i], items.get(i));
        }
    }

    public static void applyOffhandItems(Player player, NonNullList<ItemStack> items) {
        if (!items.isEmpty()) {
            player.setItemSlot(EquipmentSlot.OFFHAND, items.get(0));
        }
    }

    public static ItemStack getInventorySlot(Player player, int index) {
        if (index < 0) {
            return ItemStack.EMPTY;
        }

        if (index < SIZES[0]) {
            return player.getInventory().getItem(index);
        }

        if (index < SIZES[0] + SIZES[1]) {
            return player.getItemBySlot(ARMOR_SLOTS[index - SIZES[0]]);
        }

        return index == SIZES[0] + SIZES[1] ? player.getItemBySlot(EquipmentSlot.OFFHAND) : ItemStack.EMPTY;
    }

    public static void setInventorySlot(Player player, int index, ItemStack stack) {
        if (index < 0) {
            return;
        }

        if (index < SIZES[0]) {
            player.getInventory().setItem(index, stack);
        } else if (index < SIZES[0] + SIZES[1]) {
            player.setItemSlot(ARMOR_SLOTS[index - SIZES[0]], stack);
        } else if (index == SIZES[0] + SIZES[1]) {
            player.setItemSlot(EquipmentSlot.OFFHAND, stack);
        }
    }

    @SuppressWarnings("unchecked")
    public static CompoundTag savePlayerInventory(Player player) {
        var lists = new NonNullList[]{getMainItems(player), getArmorItems(player), getOffhandItems(player)};
        var experience = TierUtils.getTotalXpFromLevelAndProgress(player.experienceLevel, player.experienceProgress);

        if (ConfigRegistry.CONFIG.isStoreOnlyVanillaXp()) {
            experience = Math.min(experience, Math.min(player.experienceLevel * 7L, 100L));
        }

        return saveInventory(player, lists,
                player instanceof ServerPlayer sp ? AccessoryLoader.collectAccessories(sp) : Map.of(),
                player instanceof ServerPlayer sp ? BackpackLoader.collectBackpacks(sp) : Map.of(), experience);
    }

    static CompoundTag saveInventory(Player player, NonNullList<ItemStack>[] inventory,
                                    Map<String, Map<String, ItemStack>> accessories,
                                    Map<String, List<BackpackEntry>> backpacks, long experience) {
        var nbt = saveDeathData(player);
        var reg = player.registryAccess();

        for (var i = 0; i < KEY.length; i++) {
            ItemUtils.saveInventory(reg, nbt, KEY[i], withoutBlacklisted(inventory[i]));
        }

        var accessoryData = AccessoryLoader.saveNBT(accessories, reg);
        if (!accessoryData.isEmpty()) nbt.put(KEYS.getAccessories(), accessoryData);

        var backpackData = BackpackLoader.saveNBT(backpacks, reg);
        if (!backpackData.isEmpty()) nbt.put(KEYS.getBackpacks(), backpackData);

        nbt.putLong(KEYS.getTotalExperience(), Math.round(experience * ConfigRegistry.CONFIG.getXpRetentionPercent() / 100D));

        return nbt;
    }

    public static CompoundTag saveDeathData(Player player) {
        var nbt = new CompoundTag();

        nbt.store(KEYS.getId(), UUIDUtil.CODEC, UUID.randomUUID());
        nbt.store(KEYS.getPlayerId(), UUIDUtil.CODEC, player.getUUID());
        nbt.putString(KEYS.getPlayerName(), player.getName().getString());
        nbt.putString(KEYS.getDeathCause(), player.getLastDamageSource() != null ? player.getLastDamageSource().getLocalizedDeathMessage(player).getString() : "Unknown");
        nbt.putDouble(KEYS.getDeathPosX(), player.getX());
        nbt.putDouble(KEYS.getDeathPosY(), player.getY());
        nbt.putDouble(KEYS.getDeathPosZ(), player.getZ());
        nbt.putString(KEYS.getDimension(), player.level().dimension().identifier().toString());

        return nbt;
    }

    private static NonNullList<ItemStack> withoutBlacklisted(NonNullList<ItemStack> source) {
        var result = NonNullList.withSize(source.size(), ItemStack.EMPTY);

        for (var i = 0; i < source.size(); i++) {
            if (!BlacklistUtils.isBlacklisted(source.get(i))) {
                result.set(i, source.get(i));
            }
        }

        return result;
    }

    public static void excludeRetainedInventory(Player player, CompoundTag nbt) {
        var offset = 0;

        for (var i = 0; i < KEY.length; i++) {
            var items = nbt.getListOrEmpty(KEY[i]);

            for (var j = items.size() - 1; j >= 0; j--) {
                if (!getInventorySlot(player, offset + (items.getCompoundOrEmpty(j).getByteOr("Slot", (byte) 0) & 255)).isEmpty()) {
                    items.remove(j);
                }
            }

            if (items.isEmpty()) {
                nbt.remove(KEY[i]);
            }

            offset += SIZES[i];
        }
    }

    public static void clearPlayerInventory(Player player, CompoundTag nbt) {
        var offset = 0;

        for (var i = 0; i < KEY.length; i++) {
            var items = nbt.getListOrEmpty(KEY[i]);

            for (var j = 0; j < items.size(); j++) {
                setInventorySlot(player, offset + (items.getCompoundOrEmpty(j).getByteOr("Slot", (byte) 0) & 255), ItemStack.EMPTY);
            }

            offset += SIZES[i];
        }
    }

    public static boolean hasRecoverableItems(ServerPlayer player) {
        for (ItemStack stack : getMainItems(player)) {
            if (!stack.isEmpty()) {
                return true;
            }
        }

        for (ItemStack stack : getArmorItems(player)) {
            if (!stack.isEmpty()) {
                return true;
            }
        }

        for (ItemStack stack : getOffhandItems(player)) {
            if (!stack.isEmpty()) {
                return true;
            }
        }

        if (AccessoryLoader.hasAnyHandler() && !AccessoryLoader.collectAccessories(player).isEmpty()) {
            return true;
        }

        return BackpackLoader.hasHandler() && !BackpackLoader.collectBackpacks(player).isEmpty();
    }

    @SuppressWarnings("unchecked")
    public static NonNullList<ItemStack>[] createLists() {
        return new NonNullList[]{
                NonNullList.withSize(SIZES[0], ItemStack.EMPTY),
                NonNullList.withSize(SIZES[1], ItemStack.EMPTY),
                NonNullList.withSize(SIZES[2], ItemStack.EMPTY)
        };
    }


    public static double getItemScore(ItemStack stack) {
        for (Map.Entry<String, Double> entry : ConfigRegistry.CONFIG.getValuableItems().entrySet()) {
            String key = entry.getKey();
            if (key.startsWith("#")) {
                TagKey<Item> tag = TagKey.create(Registries.ITEM, Identifier.parse(key.substring(1)));
                if (stack.is(tag)) {
                    return entry.getValue();
                }
            } else {
                Identifier itemId = Identifier.tryParse(key);
                if (itemId != null && itemId.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
                    return entry.getValue();
                }
            }
        }
        return 0.0;
    }
}
