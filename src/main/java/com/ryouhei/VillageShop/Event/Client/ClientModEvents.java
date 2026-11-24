package com.ryouhei.VillageShop.Event.Client;

import com.ryouhei.VillageShop.Entity.Client.ShopNpcRenderer;
import com.ryouhei.VillageShop.Entity.ModEntities;
import com.ryouhei.VillageShop.Main;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** クライアント専用・MODバスのイベント */
@Mod.EventBusSubscriber(modid = Main.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientModEvents {

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.SHOP_NPC.get(), ShopNpcRenderer::new);
    }
}
