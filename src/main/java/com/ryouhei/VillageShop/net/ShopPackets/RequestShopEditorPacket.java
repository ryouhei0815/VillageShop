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
    private final int npcEntityId;  // >= 0 ならそのNPCのセリフもエディタで編集できる

    public RequestShopEditorPacket(String shopName) {
        this(shopName, -1, -1);
    }

    public RequestShopEditorPacket(String shopName, int bindEntityId) {
        this(shopName, bindEntityId, -1);
    }

    public RequestShopEditorPacket(String shopName, int bindEntityId, int npcEntityId) {
        this.shopName = shopName == null ? "" : shopName;
        this.bindEntityId = bindEntityId;
        this.npcEntityId = npcEntityId;
    }

    public RequestShopEditorPacket(FriendlyByteBuf buf) {
        this.shopName = buf.readUtf();
        this.bindEntityId = buf.readInt();
        this.npcEntityId = buf.readInt();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUtf(shopName);
        buf.writeInt(bindEntityId);
        buf.writeInt(npcEntityId);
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
                ShopEditorService.openEditor(player, shopName,
                        npcEntityId >= 0 ? player.level().getEntity(npcEntityId) : null);
            }
        });
        context.setPacketHandled(true);
        return true;
    }
}
