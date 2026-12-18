package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Data.ShopData.ServerShopData;
import com.ryouhei.VillageShop.Data.ShopData.ShopEditorService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** クライアント → サーバー：エディタでページの名前（カテゴリ）を変更。空なら外す */
public class SetPageNamePacket {
    private final String shopName;
    private final int page;
    private final String name;

    public SetPageNamePacket(String shopName, int page, String name) {
        this.shopName = shopName;
        this.page = page;
        this.name = name;
    }

    public SetPageNamePacket(FriendlyByteBuf buf) {
        this.shopName = buf.readUtf();
        this.page = buf.readInt();
        this.name = buf.readUtf(ServerShopData.MAX_PAGE_NAME * 4);
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUtf(shopName);
        buf.writeInt(page);
        buf.writeUtf(name, ServerShopData.MAX_PAGE_NAME * 4);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) ShopEditorService.setPageName(player, shopName, page, name);
        });
        context.setPacketHandled(true);
        return true;
    }
}
