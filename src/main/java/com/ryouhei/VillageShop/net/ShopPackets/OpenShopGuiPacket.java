package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Screen.ClientPacketHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class OpenShopGuiPacket {
    private final CompoundTag shopData;

    public OpenShopGuiPacket(CompoundTag shopData) {
        this.shopData = shopData;
    }

    public OpenShopGuiPacket(FriendlyByteBuf buf) {
        this.shopData = buf.readNbt();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeNbt(shopData);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.openShop(shopData)));
        context.setPacketHandled(true);
        return true;
    }
}
