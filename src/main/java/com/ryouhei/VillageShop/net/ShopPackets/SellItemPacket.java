package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Data.ShopData.ShopTransaction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** クライアント → サーバー：商品をお店に売る（買い取り）。times が -1 なら持っている分だけ */
public class SellItemPacket {
    private final int slot;
    private final String shopName;
    private final int times;

    public SellItemPacket(int slot, String shopName, int times) {
        this.slot = slot;
        this.shopName = shopName;
        this.times = times;
    }

    public SellItemPacket(FriendlyByteBuf buf) {
        this.slot = buf.readInt();
        this.shopName = buf.readUtf();
        this.times = buf.readInt();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeInt(slot);
        buf.writeUtf(shopName);
        buf.writeInt(times);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) ShopTransaction.sell(player, shopName, slot, times);
        });
        context.setPacketHandled(true);
        return true;
    }
}
