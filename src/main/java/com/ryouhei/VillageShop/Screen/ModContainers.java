package com.ryouhei.VillageShop.Screen;

import com.ryouhei.VillageShop.Main;
import com.ryouhei.VillageShop.Screen.Shop.ShopContainer;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModContainers {
    public static final DeferredRegister<MenuType<?>> CONTAINERS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, Main.MOD_ID);

    public static final RegistryObject<MenuType<ShopContainer>> SHOP_CONTAINER =
            CONTAINERS.register("shop", () ->
                    IForgeMenuType.create((windowId, inv, data) ->
                            new ShopContainer(windowId, inv)));






    public static void register(IEventBus bus){
        CONTAINERS.register(bus);
    }
}



