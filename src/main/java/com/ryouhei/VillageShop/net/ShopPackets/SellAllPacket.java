package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Data.ShopData.ShopTransaction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** クライアント → サーバー：お店が買い取る持ち物を、まとめて全部売る */
public class SellAllPacket {
    private final String shopName;

    public SellAllPacket(String shopName) {
        this.shopName = shopName;
    }

    public SellAllPacket(FriendlyByteBuf buf) {
        this.shopName = buf.readUtf();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUtf(shopName);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) ShopTransaction.sellAll(player, shopName);
        });
        context.setPacketHandled(true);
        return true;
    }
}
