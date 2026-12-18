package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Data.ShopData.ShopEditorService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** クライアント → サーバー：エディタで購入画面の並べ方（マス目・リスト）を変更 */
public class SetShopLayoutPacket {
    private final String shopName;
    private final boolean list;

    public SetShopLayoutPacket(String shopName, boolean list) {
        this.shopName = shopName;
        this.list = list;
    }

    public SetShopLayoutPacket(FriendlyByteBuf buf) {
        this.shopName = buf.readUtf();
        this.list = buf.readBoolean();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUtf(shopName);
        buf.writeBoolean(list);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) {
                ShopEditorService.setListLayout(player, shopName, list);
            }
        });
        context.setPacketHandled(true);
        return true;
    }
}
