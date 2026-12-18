package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Screen.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** サーバー → クライアント：購入・買い取りが成功したか（店番のお礼・おじぎ／首振りに使う） */
public class PurchaseResultPacket {
    private final boolean success;

    public PurchaseResultPacket(boolean success) {
        this.success = success;
    }

    public PurchaseResultPacket(FriendlyByteBuf buf) {
        this.success = buf.readBoolean();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeBoolean(success);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.purchaseResult(success)));
        context.setPacketHandled(true);
        return true;
    }
}
