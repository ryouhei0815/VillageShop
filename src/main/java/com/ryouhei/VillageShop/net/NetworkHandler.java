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
    private static final String PROTOCOL = "2.4";
    private static SimpleChannel INSTANCE;

    private static int packetID = 0;

    private static int id() {
        return packetID++;
    }

    public static void register() {

        INSTANCE = NetworkRegistry.ChannelBuilder
                .named(new ResourceLocation(Main.MOD_ID, "messages"))
                .networkProtocolVersion(() -> PROTOCOL)
                .clientAcceptedVersions(PROTOCOL::equals)
                .serverAcceptedVersions(PROTOCOL::equals)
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
