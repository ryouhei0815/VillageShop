package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Data.ShopData.ShopEditorService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** クライアント → サーバー：エディタ（shopName 空なら一覧）を開きたい */
public class RequestShopEditorPacket {
    private final String shopName;
    private final int bindEntityId; // >= 0 ならそのエンティティに紐づけてから開く

    public RequestShopEditorPacket(String shopName) {
        this(shopName, -1);
    }

    public RequestShopEditorPacket(String shopName, int bindEntityId) {
        this.shopName = shopName == null ? "" : shopName;
        this.bindEntityId = bindEntityId;
    }

    public RequestShopEditorPacket(FriendlyByteBuf buf) {
        this.shopName = buf.readUtf();
        this.bindEntityId = buf.readInt();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUtf(shopName);
        buf.writeInt(bindEntityId);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) return;
            if (shopName.isEmpty()) {
                ShopEditorService.openList(player);
            } else if (bindEntityId >= 0) {
                ShopEditorService.bindAndOpen(player, bindEntityId, shopName);
            } else {
                ShopEditorService.openEditor(player, shopName);
            }
        });
        context.setPacketHandled(true);
        return true;
    }
}
