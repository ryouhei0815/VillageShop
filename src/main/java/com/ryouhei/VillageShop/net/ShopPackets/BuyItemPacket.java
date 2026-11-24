package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Data.ShopData.ShopTransaction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** クライアント → サーバー：購入（slotIndex は全体のスロット番号、times = 回数 / -1 = 買えるだけ） */
public class BuyItemPacket {
    private final int slotIndex;
    private final String name;
    private final int times;

    public BuyItemPacket(int slotIndex, String name) {
        this(slotIndex, name, 1);
    }

    public BuyItemPacket(int slotIndex, String name, int times) {
        this.slotIndex = slotIndex;
        this.name = name;
        this.times = times;
    }

    public BuyItemPacket(FriendlyByteBuf buf) {
        this.slotIndex = buf.readInt();
        this.name = buf.readUtf();
        this.times = buf.readInt();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeInt(slotIndex);
        buf.writeUtf(name);
        buf.writeInt(times);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) {
                ShopTransaction.purchase(player, name, slotIndex, times);
            }
        });
        context.setPacketHandled(true);
        return true;
    }
}
