package com.ryouhei.VillageShop.Screen;

import com.ryouhei.VillageShop.Data.ShopData.ClientShopData;
import com.ryouhei.VillageShop.Screen.Editor.ShopEditorScreen;
import com.ryouhei.VillageShop.Screen.Editor.ShopListScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.List;

/** サーバーからのパケットを受けてクライアント側の処理を行う（クライアント専用） */
@OnlyIn(Dist.CLIENT)
public class ClientPacketHandler {

    public static void openShop(CompoundTag data) {
        if (Minecraft.getInstance().player == null) return;
        ClientShopData.setShopData(data);
        ClientShopData.setCurrentPage(0);
        ScreenManager.shopUI();
    }

    public static void syncShop(CompoundTag data) {
        String name = data.contains("shopName") ? data.getString("shopName") : "unknown_shop";
        if (name.equals(ClientShopData.getCurrentShopName())) {
            ClientShopData.setShopData(data);
        }
    }

    public static void openShopList(List<String> names, int bindEntityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.setScreen(new ShopListScreen(names, bindEntityId));
    }

    public static void openShopEditor(CompoundTag data, List<String> objectives) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String name = data.getString("shopName");
        if (mc.screen instanceof ShopEditorScreen editor && editor.getShopName().equals(name)) {
            editor.updateData(data, objectives);
        } else {
            mc.setScreen(new ShopEditorScreen(data, objectives));
        }
    }
}
