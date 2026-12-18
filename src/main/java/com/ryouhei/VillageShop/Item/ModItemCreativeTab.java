package com.ryouhei.VillageShop.Item;


import com.ryouhei.VillageShop.Main;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public class ModItemCreativeTab {
    public static final DeferredRegister<CreativeModeTab> TABS
            = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Main.MOD_ID);

    public static final RegistryObject<CreativeModeTab> MODTAB = TABS.register("modtab",
            ()-> CreativeModeTab.builder().title(Component.translatable(Main.MOD_ID +"tab")).
                    icon(ModItems.SPAWN_VILLAGER.get()::getDefaultInstance)
                    .displayItems((itemDisplayParameters, event) -> {

                        event.accept(ModItems.SPAWN_VILLAGER.get());
                        event.accept(ModItems.SPAWN_SHOP_NPC.get());
                        event.accept(ModItems.SHOP_STALL.get());
                        event.accept(ModItems.JOB_VILLAGER.get());
                        event.accept(ModItems.ROTATE_VILLAGER.get());
                        event.accept(ModItems.NAME_VILLAGER.get());
                        event.accept(ModItems.INVINCIBLE_VILLAGER.get());
                    })
                    .build());

    public static void register(IEventBus eventBus){

         TABS.register(eventBus);

    }
}


