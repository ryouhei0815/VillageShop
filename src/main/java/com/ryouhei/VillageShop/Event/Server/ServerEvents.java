package com.ryouhei.VillageShop.Event.Server;

import com.ryouhei.VillageShop.Data.ShopData.ServerShopData;
import com.ryouhei.VillageShop.Data.ShopData.ShopBinding;
import com.ryouhei.VillageShop.Data.ShopData.ShopDataManager;
import com.ryouhei.VillageShop.Data.ShopData.ShopEditorService;
import com.ryouhei.VillageShop.Entity.ShopNpcEntity;
import com.ryouhei.VillageShop.Item.ModItems;
import com.ryouhei.VillageShop.Main;
import com.ryouhei.VillageShop.net.NetworkHandler;
import com.ryouhei.VillageShop.net.ShopPackets.OpenShopGuiPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;


@Mod.EventBusSubscriber(modid = Main.MOD_ID)
public class ServerEvents {

    /**
     * プレイヤーがエンティティを右クリックした時。
     * NBT の shopName（ForgeData.shopName）が付いているエンティティならショップを開く。
     * 村人・ショップNPC は道具アイテムでの操作もできる。
     */
    @SubscribeEvent
    public static void onPlayerRightClick(PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity().level().isClientSide) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            // オフハンドの操作はショップ付きエンティティでは無効化（バニラの取引画面などを開かせない）
            if (ShopBinding.hasShop(event.getTarget())) consume(event);
            return;
        }

        Entity target = event.getTarget();
        Item held = player.getMainHandItem().getItem();

        // OP がリードを持っているときは、ショップを開かずにリードを付けさせる（ショップ屋台に入れるため）
        if (held == Items.LEAD && target instanceof Mob mob && ShopEditorService.canEdit(player)) {
            if (mob.isLeashed() && mob.getLeashHolder() == player) {
                player.displayClientMessage(Component.literal("リードを外しました").withStyle(ChatFormatting.GRAY), true);
            } else if (!mob.isLeashed()) {
                // 村人はマイクラの決まりでリードを付けられないので、ここで付ける（ほかの MOB は標準の処理に任せる）
                if (mob instanceof net.minecraft.world.entity.npc.AbstractVillager) {
                    mob.setLeashedTo(player, true);
                    if (!player.getAbilities().instabuild) player.getMainHandItem().shrink(1);
                    consume(event);
                }
                player.sendSystemMessage(Component.literal("リードを付けました。").withStyle(ChatFormatting.GREEN)
                        .append(Component.literal("ショップ屋台の近くまで連れていき、屋台を右クリックすると中に入ります。"
                                + "外すときは、もう一度リードを持って右クリックしてください。").withStyle(ChatFormatting.GRAY)));
            }
            return;
        }

        // ===== 道具アイテム（村人・ショップNPC） =====
        if (target instanceof Villager || target instanceof ShopNpcEntity) {
            Mob mob = (Mob) target;

            if (held == ModItems.ROTATE_VILLAGER.get()) {
                rotateMob(mob, player);
                consume(event);
                return;
            }
            if (held == ModItems.JOB_VILLAGER.get() && target instanceof Villager villager) {
                changeJobVillager(villager, player);
                consume(event);
                return;
            }
            if (held == ModItems.INVINCIBLE_VILLAGER.get()) {
                mob.setInvulnerable(!mob.isInvulnerable());
                player.displayClientMessage(Component.literal("Invulnerableを" + mob.isInvulnerable() + "に変更しました").withStyle(ChatFormatting.GREEN), true);
                consume(event);
                return;
            }
            // ===== shopName変更アイテム（全エンティティ対象・OPのみ） =====
            if (held == ModItems.NAME_VILLAGER.get()) {
                changeShopName(target, player.getMainHandItem(), player);
                consume(event);
                return;
            }
            // ショップNPC にプレイヤーの頭 → スキン変更、防具 → 装備、ハサミ → 防具を外す（ShopNpcEntity 側で処理）
            if (target instanceof ShopNpcEntity
                    && ShopNpcEntity.canUseEditItem(player, player.getMainHandItem())) {
                return;
            }
        }

        migrateNameToTag(target);
        String shopName = ShopBinding.getShopName(target);
        boolean canEdit = ShopEditorService.canEdit(player);

        // ===== OP がスニーク + 素手 → 設定UI =====
        if (canEdit && player.isShiftKeyDown() && player.getMainHandItem().isEmpty()
                && (target instanceof Villager || target instanceof ShopNpcEntity || !shopName.isEmpty())) {
            consume(event);
            if (shopName.isEmpty()) {
                // まだ紐づいていない → ショップ一覧から選んで紐づける
                ShopEditorService.openList(player, target.getId());
            } else {
                ShopEditorService.openEditor(player, shopName, target);   // 右クリックしたNPCのセリフも編集できる
            }
            return;
        }

        if (shopName.isEmpty()) return;

        // ===== ショップを開く =====
        consume(event);
        openShopFor(player, target);
    }

    /**
     * そのNPCのショップを開く（閉店中ならメッセージだけ）。屋台を右クリックしたときにも使う
     */
    public static void openShopFor(ServerPlayer player, Entity target) {
        String shopName = ShopBinding.getShopName(target);
        if (shopName.isEmpty()) return;
        boolean canEdit = ShopEditorService.canEdit(player);
        // 閉店中（NPCごと）はメッセージだけ出して開かない
        if (ShopBinding.isClosed(target)) {
            String msg = ShopBinding.getClosedMessage(target).replace("{name}", player.getName().getString())
                    .replace("{player}", player.getName().getString());
            player.displayClientMessage(Component.literal(target.getName().getString() + "「" + msg + "」").withStyle(ChatFormatting.GOLD), true);
            return;
        }
        ServerShopData shop = ShopDataManager.getInstance().getShop(shopName).orElse(null);
        if (shop == null) {
            if (canEdit) {
                player.displayClientMessage(Component.literal("ショップ '" + shopName + "' は存在しません（スニーク+素手で右クリックで作成）").withStyle(ChatFormatting.RED), true);
            }
            return;
        }
        CompoundTag data = shop.getDataTagFor(player);
        // クリックした NPC（ショップ画面の右下に店番として表示する）
        data.putInt("npcId", target.getId());
        data.putString("npcName", target.getName().getString());
        // ショップを開く前のセリフ（スニークしながら右クリックで飛ばせる）
        String greeting = ShopBinding.getGreeting(target);
        if (!greeting.isEmpty() && !player.isShiftKeyDown()) {
            data.putString("greeting", greeting);
        }
        NetworkHandler.sendToPlayer(new OpenShopGuiPacket(data), player);
    }

    /** イベントをキャンセルし、オフハンドでの再処理もさせない */
    private static void consume(PlayerInteractEvent.EntityInteract event) {
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
    }

    /**
     * 旧バージョン互換：名前でショップを開いていた村人に、初回だけ shopName タグを付ける。
     * （タグが無く、名前と同じショップが存在する村人のみ）
     */
    private static void migrateNameToTag(Entity target) {
        if (!(target instanceof Villager) || ShopBinding.hasShop(target) || !target.hasCustomName()) return;
        String name = target.getName().getString();
        if (ShopDataManager.getInstance().shopExists(name)) {
            ShopBinding.setShopName(target, name);
            Main.LOGGER.info("Migrated villager name '{}' to shopName tag", name);
        }
    }

    private static void changeShopName(Entity target, ItemStack item, ServerPlayer player) {
        if (!ShopEditorService.canEdit(player)) {
            player.displayClientMessage(Component.literal("権限がありません").withStyle(ChatFormatting.RED), true);
            return;
        }

        if (player.isShiftKeyDown()) {
            ShopBinding.setShopName(target, null);
            player.displayClientMessage(Component.literal(target.getName().getString() + " のショップの紐づけを解除しました").withStyle(ChatFormatting.YELLOW), true);
            return;
        }

        if (!item.hasCustomHoverName()) {
            player.displayClientMessage(Component.literal("金床でアイテムにショップ名を付けてください").withStyle(ChatFormatting.RED), true);
            return;
        }

        String shopName = item.getHoverName().getString();
        if (!ShopEditorService.isValidName(shopName)) {
            player.displayClientMessage(Component.literal("ショップ名が不正です").withStyle(ChatFormatting.RED), true);
            return;
        }

        ShopBinding.setShopName(target, shopName);
        boolean exists = ShopDataManager.getInstance().shopExists(shopName);
        player.displayClientMessage(Component.literal("shopName を '" + shopName + "' に変更しました"
                        + (exists ? "" : "（ショップ未作成：スニーク+素手で右クリックで作成）"))
                .withStyle(exists ? ChatFormatting.GREEN : ChatFormatting.GOLD), true);
    }

    /** サーバー停止時に保存 */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ShopDataManager.getInstance().onServerStopping();
    }

    /** サーバーパスを設定してデータを読み込み */
    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        ShopDataManager.getInstance().initialize(event.getServer());
    }

    private static void rotateMob(Mob mob, ServerPlayer serverPlayer) {
        float newYRot = (mob.getYRot() + 45) % 360.0f;
        if (newYRot < 0) {
            newYRot += 360.0f;
        }

        mob.setYRot(newYRot);
        mob.setYBodyRot(newYRot);
        mob.setYHeadRot(newYRot);
        Component component = mob.getName().plainCopy().append("を" + newYRot + "に変更しました").withStyle(ChatFormatting.GREEN);
        serverPlayer.displayClientMessage(component, true);
    }

    private static void changeJobVillager(Villager villager, ServerPlayer serverPlayer) {
        VillagerData currentData = villager.getVillagerData();
        VillagerProfession nextProfession = getNextProfession(currentData.getProfession());
        villager.setVillagerData(currentData.setProfession(nextProfession));
        serverPlayer.displayClientMessage(Component.literal("職業変更しました").withStyle(ChatFormatting.GREEN), true);
    }

    private static VillagerProfession getNextProfession(VillagerProfession current) {
        List<VillagerProfession> allProfessions = new ArrayList<>();
        for (Holder<VillagerProfession> holder : BuiltInRegistries.VILLAGER_PROFESSION.asHolderIdMap()) {
            allProfessions.add(holder.value());
        }

        if (allProfessions.isEmpty()) {
            return VillagerProfession.NONE;
        }

        int currentIndex = allProfessions.indexOf(current);
        if (currentIndex >= 0 && currentIndex < allProfessions.size() - 1) {
            return allProfessions.get(currentIndex + 1);
        }
        return allProfessions.get(0);
    }
}
