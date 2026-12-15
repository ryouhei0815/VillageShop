package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Data.ShopData.ShopBinding;
import com.ryouhei.VillageShop.Data.ShopData.ShopEditorService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** クライアント → サーバー：エディタでNPCのセリフ（ショップを開く前に出るもの）を保存する。空なら消す */
public class SetGreetingPacket {
    private final String shopName;
    private final int entityId;
    private final String greeting;

    public SetGreetingPacket(String shopName, int entityId, String greeting) {
        this.shopName = shopName;
        this.entityId = entityId;
        this.greeting = greeting == null ? "" : greeting;
    }

    public SetGreetingPacket(FriendlyByteBuf buf) {
        this.shopName = buf.readUtf();
        this.entityId = buf.readInt();
        this.greeting = buf.readUtf(ShopBinding.MAX_GREETING * 4);
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUtf(shopName);
        buf.writeInt(entityId);
        buf.writeUtf(greeting, ShopBinding.MAX_GREETING * 4);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) {
                ShopEditorService.setGreeting(player, shopName, entityId, greeting);
            }
        });
        context.setPacketHandled(true);
        return true;
    }
}
