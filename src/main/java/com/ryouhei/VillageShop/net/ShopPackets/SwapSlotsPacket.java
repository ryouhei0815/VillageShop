package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Data.ShopData.ShopEditorService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** クライアント → サーバー：エディタでスロットを入れ替える（ドラッグ＆ドロップ） */
public class SwapSlotsPacket {
    private final String shopName;
    private final int a, b;

    public SwapSlotsPacket(String shopName, int a, int b) {
        this.shopName = shopName;
        this.a = a;
        this.b = b;
    }

    public SwapSlotsPacket(FriendlyByteBuf buf) {
        this.shopName = buf.readUtf();
        this.a = buf.readInt();
        this.b = buf.readInt();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUtf(shopName);
        buf.writeInt(a);
        buf.writeInt(b);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) ShopEditorService.swapSlots(player, shopName, a, b);
        });
        context.setPacketHandled(true);
        return true;
    }
}
