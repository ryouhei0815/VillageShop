package com.ryouhei.VillageShop;

import com.mojang.logging.LogUtils;
import com.ryouhei.VillageShop.Entity.ModEntities;
import com.ryouhei.VillageShop.Event.Commands.ShopSetting;
import com.ryouhei.VillageShop.Item.ModItemCreativeTab;
import com.ryouhei.VillageShop.Item.ModItems;
import com.ryouhei.VillageShop.Screen.ModContainers;
import com.ryouhei.VillageShop.Screen.Shop.ShopScreen;
import com.ryouhei.VillageShop.net.NetworkHandler;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

// The value here should match an entry in the META-INF/mods.toml file
@Mod("village_shop")
public class Main {
public static final String MOD_ID = "village_shop";
public static final Logger LOGGER = LogUtils.getLogger();
public static final int SlotColumns = 8; // 1ページの横のスロット数
public static final int SlotRows = 4;    // 1ページの縦のスロット数
public static final int SlotPx = 27;     // スロット1つの大きさ（ふつうのスロット18の1.5倍）
public static final int SlotSize = SlotColumns * SlotRows;   // 1ページのスロット数（32）
public static final int MaxPages = 14;   // 最大ページ数
public static final int TotalSlots = SlotSize * MaxPages; // 全スロット数（448。slot番号 = ページ*32 + 位置）

public Main() {

    IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
    MinecraftForge.EVENT_BUS.register(this);
    MinecraftForge.EVENT_BUS.addListener(this::registerCommands);
    ModItems.ITEMS.register(bus);
    ModItemCreativeTab.TABS.register(bus);
    ModContainers.register(bus);
    ModEntities.register(bus);
    com.ryouhei.VillageShop.Block.ModBlocks.register(bus);
    bus.addListener(this::commonSetup);
    bus.addListener(this::clientSetup);


}


    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(NetworkHandler::register);
    }




@SubscribeEvent
public void clientSetup(final FMLClientSetupEvent event) {
    event.enqueueWork(() -> {
        MenuScreens.register(ModContainers.SHOP_CONTAINER.get(), ShopScreen::new);
    });
}

    private void registerCommands(RegisterCommandsEvent event) {

        ShopSetting.register(event.getDispatcher(),event.getBuildContext());

    }




}