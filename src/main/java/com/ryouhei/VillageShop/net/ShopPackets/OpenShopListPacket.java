package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Screen.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

/** サーバー → クライアント：ショップ一覧画面を開く */
public class OpenShopListPacket {
    private final List<String> shopNames;
    private final int bindEntityId; // -1 = 通常 / それ以外 = 紐づけモード

    public OpenShopListPacket(List<String> shopNames, int bindEntityId) {
        this.shopNames = shopNames;
        this.bindEntityId = bindEntityId;
    }

    public OpenShopListPacket(FriendlyByteBuf buf) {
        this.shopNames = buf.readList(FriendlyByteBuf::readUtf);
        this.bindEntityId = buf.readInt();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeCollection(shopNames, FriendlyByteBuf::writeUtf);
        buf.writeInt(bindEntityId);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.openShopList(shopNames, bindEntityId)));
        context.setPacketHandled(true);
        return true;
    }
}
