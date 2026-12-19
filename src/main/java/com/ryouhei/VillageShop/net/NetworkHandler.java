package com.ryouhei.VillageShop.net;

import com.ryouhei.VillageShop.Main;
import com.ryouhei.VillageShop.net.ShopPackets.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public class NetworkHandler {
    /**
     * 通信の版。「メジャー.マイナー」で、メジャーが同じなら違う版どうしでも接続できる。
     *
     * 互換を保つための決まり（守れない変更をするときはメジャーを上げる）:
     * - 登録の順番（= パケットの番号）は変えない。新しいパケットは register() のいちばん最後に足す
     * - 今あるパケットの項目は消さない・並べ替えない。足すときは最後に足し、読む側は buf.isReadable() を確かめる
     * - 商品データ（NBT）の項目は足すだけにする（知らない項目は ShopData がそのまま残す）
     * なお、新しいブロック・アイテムを足した版には、それを知らない古いクライアントは Forge の決まりで入れない。
     */
    private static final int PROTOCOL_MAJOR = 3;
    private static final int PROTOCOL_MINOR = 4;
    private static final String PROTOCOL = PROTOCOL_MAJOR + "." + PROTOCOL_MINOR;

    /** 相手の版とつながるか（メジャーが同じか）。MOD が入っていない相手は不可 */
    static boolean isCompatible(String version) {
        return version != null && version.matches(PROTOCOL_MAJOR + "\\.\\d+");
    }

    private static SimpleChannel INSTANCE;

    private static int packetID = 0;

    private static int id() {
        return packetID++;
    }

    public static void register() {

        INSTANCE = NetworkRegistry.ChannelBuilder
                .named(new ResourceLocation(Main.MOD_ID, "messages"))
                .networkProtocolVersion(() -> PROTOCOL)
                .clientAcceptedVersions(NetworkHandler::isCompatible)
                .serverAcceptedVersions(NetworkHandler::isCompatible)
                .simpleChannel();

        // クライアント → サーバー
        INSTANCE.messageBuilder(BuyItemPacket.class, id(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(BuyItemPacket::new)
                .encoder(BuyItemPacket::toBytes)
                .consumerMainThread(BuyItemPacket::handle)
                .add();

        INSTANCE.messageBuilder(RequestShopEditorPacket.class, id(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(RequestShopEditorPacket::new)
                .encoder(RequestShopEditorPacket::toBytes)
                .consumerMainThread(RequestShopEditorPacket::handle)
                .add();

        INSTANCE.messageBuilder(SaveShopSlotPacket.class, id(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(SaveShopSlotPacket::new)
                .encoder(SaveShopSlotPacket::toBytes)
                .consumerMainThread(SaveShopSlotPacket::handle)
                .add();

        INSTANCE.messageBuilder(SwapSlotsPacket.class, id(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(SwapSlotsPacket::new)
                .encoder(SwapSlotsPacket::toBytes)
                .consumerMainThread(SwapSlotsPacket::handle)
                .add();

        INSTANCE.messageBuilder(SellItemPacket.class, id(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(SellItemPacket::new)
                .encoder(SellItemPacket::toBytes)
                .consumerMainThread(SellItemPacket::handle)
                .add();

        INSTANCE.messageBuilder(SetKeeperLinesPacket.class, id(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(SetKeeperLinesPacket::new)
                .encoder(SetKeeperLinesPacket::toBytes)
                .consumerMainThread(SetKeeperLinesPacket::handle)
                .add();

        INSTANCE.messageBuilder(SetGreetingPacket.class, id(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(SetGreetingPacket::new)
                .encoder(SetGreetingPacket::toBytes)
                .consumerMainThread(SetGreetingPacket::handle)
                .add();

        INSTANCE.messageBuilder(SetShopThemePacket.class, id(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(SetShopThemePacket::new)
                .encoder(SetShopThemePacket::toBytes)
                .consumerMainThread(SetShopThemePacket::handle)
                .add();

        // サーバー → クライアント
        INSTANCE.messageBuilder(PurchaseResultPacket.class, id(), NetworkDirection.PLAY_TO_CLIENT)
                .decoder(PurchaseResultPacket::new)
                .encoder(PurchaseResultPacket::toBytes)
                .consumerMainThread(PurchaseResultPacket::handle)
                .add();

        INSTANCE.messageBuilder(OpenShopGuiPacket.class, id(), NetworkDirection.PLAY_TO_CLIENT)
                .decoder(OpenShopGuiPacket::new)
                .encoder(OpenShopGuiPacket::toBytes)
                .consumerMainThread(OpenShopGuiPacket::handle)
                .add();

        INSTANCE.messageBuilder(ShopDataSyncPacket.class, id(), NetworkDirection.PLAY_TO_CLIENT)
                .decoder(ShopDataSyncPacket::new)
                .encoder(ShopDataSyncPacket::toBytes)
                .consumerMainThread(ShopDataSyncPacket::handle)
                .add();

        INSTANCE.messageBuilder(OpenShopListPacket.class, id(), NetworkDirection.PLAY_TO_CLIENT)
                .decoder(OpenShopListPacket::new)
                .encoder(OpenShopListPacket::toBytes)
                .consumerMainThread(OpenShopListPacket::handle)
                .add();

        INSTANCE.messageBuilder(OpenShopEditorPacket.class, id(), NetworkDirection.PLAY_TO_CLIENT)
                .decoder(OpenShopEditorPacket::new)
                .encoder(OpenShopEditorPacket::toBytes)
                .consumerMainThread(OpenShopEditorPacket::handle)
                .add();

        // ここから下は 3.1 で追加。新しいパケットはこの後ろに足す（上の順番は変えない）
        INSTANCE.messageBuilder(SetPageNamePacket.class, id(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(SetPageNamePacket::new)
                .encoder(SetPageNamePacket::toBytes)
                .consumerMainThread(SetPageNamePacket::handle)
                .add();

        // 3.2 で追加
        INSTANCE.messageBuilder(SetShopLayoutPacket.class, id(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(SetShopLayoutPacket::new)
                .encoder(SetShopLayoutPacket::toBytes)
                .consumerMainThread(SetShopLayoutPacket::handle)
                .add();

        // 3.3 で追加
        INSTANCE.messageBuilder(SellAllPacket.class, id(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(SellAllPacket::new)
                .encoder(SellAllPacket::toBytes)
                .consumerMainThread(SellAllPacket::handle)
                .add();

        // 3.4 で追加
        INSTANCE.messageBuilder(SetDisplayNamePacket.class, id(), NetworkDirection.PLAY_TO_SERVER)
                .decoder(SetDisplayNamePacket::new)
                .encoder(SetDisplayNamePacket::toBytes)
                .consumerMainThread(SetDisplayNamePacket::handle)
                .add();

        Main.LOGGER.info("Registered {} network packets", packetID);
    }

    public static SimpleChannel getInstance() {
        return INSTANCE;
    }

    public static void sendToPlayer(Object packet, ServerPlayer player) {
        if (INSTANCE != null) {
            INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    public static void sendToServer(Object packet) {
        if (INSTANCE != null) {
            INSTANCE.sendToServer(packet);
        }
    }
}
