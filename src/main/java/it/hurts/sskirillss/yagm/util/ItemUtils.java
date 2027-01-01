package it.hurts.sskirillss.yagm.util;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;

public class ItemUtils {

    /**
     * Encodes the given stack into its NBT representation (Minecraft 26.x serializes item stacks
     * through their codec instead of the removed {@code ItemStack#save} helpers).
     */
    public static Tag encode(HolderLookup.Provider provider, ItemStack stack) {
        return ItemStack.CODEC.encodeStart(provider.createSerializationContext(NbtOps.INSTANCE), stack)
                .getOrThrow();
    }

    public static ItemStack decode(HolderLookup.Provider provider, Tag tag) {
        if (tag == null) {
            return ItemStack.EMPTY;
        }

        return ItemStack.CODEC.parse(provider.createSerializationContext(NbtOps.INSTANCE), tag)
                .result()
                .orElse(ItemStack.EMPTY);
    }

    public static void saveInventory(HolderLookup.Provider provider, CompoundTag compound, String key, NonNullList<ItemStack> inventory) {
        ListTag listTag = new ListTag();

        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.get(i);
            if (!stack.isEmpty()) {
                CompoundTag itemTag = new CompoundTag();
                itemTag.put("Item", encode(provider, stack));
                itemTag.putByte("Slot", (byte) i);
                listTag.add(itemTag);
            }
        }

        if (!listTag.isEmpty()) {
            compound.put(key, listTag);
        }
    }

    public static void readInventory(HolderLookup.Provider provider, CompoundTag compound, String key, NonNullList<ItemStack> inventory) {
        if (!compound.contains(key)) {
            return;
        }

        ListTag listTag = compound.getListOrEmpty(key);

        for (int i = 0; i < listTag.size(); i++) {
            CompoundTag itemTag = listTag.getCompoundOrEmpty(i);
            int slot = itemTag.getByteOr("Slot", (byte) 0) & 255;

            if (slot < inventory.size()) {
                ItemStack stack = decode(provider, itemTag.get("Item"));
                inventory.set(slot, stack);
            }
        }
    }

    public static void saveItemList(HolderLookup.Provider provider, CompoundTag compound, String key, Collection<ItemStack> items) {
        ListTag listTag = new ListTag();

        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                listTag.add(encode(provider, stack));
            }
        }

        if (!listTag.isEmpty()) {
            compound.put(key, listTag);
        }
    }

    public static NonNullList<ItemStack> readItemList(HolderLookup.Provider provider, CompoundTag compound, String key) {
        NonNullList<ItemStack> items = NonNullList.create();

        if (!compound.contains(key)) {
            return items;
        }

        ListTag listTag = compound.getListOrEmpty(key);

        for (int i = 0; i < listTag.size(); i++) {
            ItemStack stack = decode(provider, listTag.get(i));
            if (!stack.isEmpty()) {
                items.add(stack);
            }
        }
        return items;
    }
}
