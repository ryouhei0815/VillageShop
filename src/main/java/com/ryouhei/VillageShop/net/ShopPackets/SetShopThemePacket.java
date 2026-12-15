package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Data.ShopData.ShopEditorService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** クライアント → サーバー：エディタでショップ画面の見た目（テーマ）を変更 */
public class SetShopThemePacket {
    private final String shopName;
    private final String theme;

    public SetShopThemePacket(String shopName, String theme) {
        this.shopName = shopName;
        this.theme = theme;
    }

    public SetShopThemePacket(FriendlyByteBuf buf) {
        this.shopName = buf.readUtf();
        this.theme = buf.readUtf(64);
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUtf(shopName);
        buf.writeUtf(theme, 64);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) {
                ShopEditorService.setTheme(player, shopName, theme);
            }
        });
        context.setPacketHandled(true);
        return true;
    }
}
