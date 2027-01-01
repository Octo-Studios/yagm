package it.hurts.sskirillss.yagm.init;

import dev.architectury.registry.CreativeTabRegistry;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import it.hurts.sskirillss.yagm.YAGMCommon;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;


public class CreativeTabsRegistry {

    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(YAGMCommon.MODID, Registries.CREATIVE_MODE_TAB);

    public static final RegistrySupplier<CreativeModeTab> YAGM = TABS.register(
            "yagm",
            () -> CreativeTabRegistry.create(
                    Component.translatable("categorie.yagm.main"),
                    () -> new ItemStack(ItemsRegistry.GRAVESTONE_TIER_3.get())
            )
    );

    public static void init() {
        TABS.register();

        CreativeModeTabEvents.modifyOutputEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, YAGMCommon.id("yagm")))
                .register(output -> {
                    for (RegistrySupplier<Item> item : ItemsRegistry.ITEMS) {
                        output.accept(item.get());
                    }
                });
    }
}