package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Screen.ClientPacketHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

/** サーバー → クライアント：ショップ編集画面を開く/更新する */
public class OpenShopEditorPacket {
    private final CompoundTag shopData;
    private final List<String> objectives;

    public OpenShopEditorPacket(CompoundTag shopData, List<String> objectives) {
        this.shopData = shopData;
        this.objectives = objectives;
    }

    public OpenShopEditorPacket(FriendlyByteBuf buf) {
        this.shopData = buf.readNbt();
        this.objectives = buf.readList(FriendlyByteBuf::readUtf);
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeNbt(shopData);
        buf.writeCollection(objectives, FriendlyByteBuf::writeUtf);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.openShopEditor(shopData, objectives)));
        context.setPacketHandled(true);
        return true;
    }
}
