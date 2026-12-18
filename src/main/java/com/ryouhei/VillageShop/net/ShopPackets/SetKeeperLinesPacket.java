package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Data.ShopData.ShopEditorService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** クライアント → サーバー：エディタで店番のセリフ（場面 → セリフの一覧）を保存する */
public class SetKeeperLinesPacket {
    private final String shopName;
    private final CompoundTag lines;

    public SetKeeperLinesPacket(String shopName, CompoundTag lines) {
        this.shopName = shopName;
        this.lines = lines;
    }

    public SetKeeperLinesPacket(FriendlyByteBuf buf) {
        this.shopName = buf.readUtf();
        this.lines = buf.readNbt();
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUtf(shopName);
        buf.writeNbt(lines);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) ShopEditorService.setKeeperLines(player, shopName, lines);
        });
        context.setPacketHandled(true);
        return true;
    }
}
