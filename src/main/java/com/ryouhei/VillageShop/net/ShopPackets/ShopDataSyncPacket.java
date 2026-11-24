package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Screen.ClientPacketHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class ShopDataSyncPacket {
    private final CompoundTag shopData;

    public ShopDataSyncPacket(CompoundTag shopData) {
        this.shopData = shopData;
    }

    public ShopDataSyncPacket(FriendlyByteBuf buf) {
        this.shopData = buf.readNbt();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeNbt(shopData);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.syncShop(shopData)));
        context.setPacketHandled(true);
        return true;
    }
}
