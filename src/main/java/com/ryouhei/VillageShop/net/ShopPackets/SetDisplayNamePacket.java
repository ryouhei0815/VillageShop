package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Data.ShopData.ServerShopData;
import com.ryouhei.VillageShop.Data.ShopData.ShopEditorService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** クライアント → サーバー：エディタで、お客さんに見せるショップの名前（表示名）を変更 */
public class SetDisplayNamePacket {
    private final String shopName;
    private final String name;

    public SetDisplayNamePacket(String shopName, String name) {
        this.shopName = shopName;
        this.name = name;
    }

    public SetDisplayNamePacket(FriendlyByteBuf buf) {
        this.shopName = buf.readUtf();
        this.name = buf.readUtf(ServerShopData.MAX_DISPLAY_NAME * 4);
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUtf(shopName);
        buf.writeUtf(name, ServerShopData.MAX_DISPLAY_NAME * 4);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) ShopEditorService.setDisplayName(player, shopName, name);
        });
        context.setPacketHandled(true);
        return true;
    }
}
