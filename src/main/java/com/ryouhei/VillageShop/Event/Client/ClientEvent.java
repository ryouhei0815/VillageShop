package com.ryouhei.VillageShop.Event.Client;

import com.ryouhei.VillageShop.Block.ShopStallBlock;
import com.ryouhei.VillageShop.Main;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** クライアント専用・FORGEバスのイベント */
@Mod.EventBusSubscriber(modid = Main.MOD_ID, value = Dist.CLIENT)
public class ClientEvent {

    /** 屋台を見ているときの黒い枠線（ブロックの選択枠）を出さない */
    @SubscribeEvent
    public static void onBlockHighlight(RenderHighlightEvent.Block event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockState(event.getTarget().getBlockPos()).getBlock() instanceof ShopStallBlock) {
            event.setCanceled(true);
        }
    }

    /** 屋台の中に立っている NPC・村人の名前を出さない（店名は看板に出る。外に出すと名前も戻る） */
    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (event.getEntity() instanceof Mob mob && mob.isNoAi()
                && mob.level().getBlockState(mob.blockPosition()).getBlock() instanceof ShopStallBlock) {
            event.setResult(Event.Result.DENY);
        }
    }
}
