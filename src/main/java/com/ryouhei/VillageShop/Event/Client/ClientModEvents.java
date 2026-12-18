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

    /** 屋台のツタの色（バニラのツタは灰色の絵に、その場所の葉の色を付けている） */
    @SubscribeEvent
    public static void registerBlockColors(net.minecraftforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> level != null && pos != null
                        ? net.minecraft.client.renderer.BiomeColors.getAverageFoliageColor(level, pos)
                        : net.minecraft.world.level.FoliageColor.getDefaultColor(),
                com.ryouhei.VillageShop.Block.ModBlocks.SHOP_STALL.get());
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.SHOP_NPC.get(), ShopNpcRenderer::new);
        event.registerBlockEntityRenderer(com.ryouhei.VillageShop.Block.ModBlocks.SHOP_STALL_BE.get(),
                com.ryouhei.VillageShop.Block.Client.ShopStallRenderer::new);
    }
}
