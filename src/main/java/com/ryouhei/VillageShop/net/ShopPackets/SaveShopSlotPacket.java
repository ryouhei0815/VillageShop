package com.ryouhei.VillageShop.net.ShopPackets;

import com.ryouhei.VillageShop.Data.ShopData.ShopEditorService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** クライアント → サーバー：エディタでスロットを保存/削除 */
public class SaveShopSlotPacket {
    private final String shopName;
    private final int slot;
    private final CompoundTag entry; // null = 削除

    public SaveShopSlotPacket(String shopName, int slot, CompoundTag entry) {
        this.shopName = shopName;
        this.slot = slot;
        this.entry = entry;
    }

    public SaveShopSlotPacket(FriendlyByteBuf buf) {
        this.shopName = buf.readUtf();
        this.slot = buf.readInt();
        this.entry = buf.readBoolean() ? buf.readNbt() : null;
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUtf(shopName);
        buf.writeInt(slot);
        buf.writeBoolean(entry != null);
        if (entry != null) buf.writeNbt(entry);
    }

    public boolean handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) {
                ShopEditorService.saveSlot(player, shopName, slot, entry);
            }
        });
        context.setPacketHandled(true);
        return true;
    }
}
