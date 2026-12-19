package com.ryouhei.VillageShop.Block;

import com.ryouhei.VillageShop.Data.ShopData.ShopBinding;
import com.ryouhei.VillageShop.Data.ShopData.ShopDataManager;
import com.ryouhei.VillageShop.Screen.Shop.ShopTheme;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * 屋台の本体（左下）に置くブロックエンティティ。中に入っている NPC・村人の UUID を覚えておき、
 * ときどき「その場から動いていないか」「紐づいたショップの見た目が変わっていないか」を確かめる。
 */
public class ShopStallBlockEntity extends BlockEntity {
    private UUID npc;
    private int tickCount;
    /** 屋台に飾る（クライアントに送る）もの：ショップ名と、カウンターに並べる商品（最大3つ） */
    private String displayName = "";
    private final java.util.List<net.minecraft.world.item.ItemStack> displayItems = new java.util.ArrayList<>();

    public String getDisplayName() {
        return displayName;
    }

    public java.util.List<net.minecraft.world.item.ItemStack> getDisplayItems() {
        return displayItems;
    }

    public ShopStallBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.SHOP_STALL_BE.get(), pos, state);
    }

    public UUID getNpc() {
        return npc;
    }

    public void setNpc(UUID uuid) {
        this.npc = uuid;
        setChanged();
    }

    /** 中の NPC（読み込まれていなければ null） */
    public Entity getNpcEntity() {
        if (npc == null || !(level instanceof ServerLevel server)) return null;
        return server.getEntity(npc);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ShopStallBlockEntity be) {
        if (++be.tickCount % 20 != 0) return;
        Entity e = be.getNpcEntity();
        if (e == null) {
            be.updateDisplay(level, pos, state, "", java.util.List.of());
            return;
        }
        // 押されたりしてずれていたら元の場所に戻す
        double[] spot = ShopStallBlock.npcSpot(pos, state);
        if (e.distanceToSqr(spot[0], spot[1], spot[2]) > 0.09) {
            e.teleportTo(spot[0], spot[1], spot[2]);
        }
        if (e instanceof Mob mob) ShopStallBlock.faceFront(mob, state);
        // 紐づいたショップの見た目に合わせる
        String shopName = ShopBinding.getShopName(e);
        String[] shown = {shopName};   // 表示名が付いていれば、屋根にはそちらを出す
        java.util.List<net.minecraft.world.item.ItemStack> items = new java.util.ArrayList<>();
        if (!shopName.isEmpty()) {
            ShopDataManager.getInstance().getShop(shopName).ifPresent(shop -> {
                shown[0] = shop.getShownName();
                ShopTheme theme = shop.getTheme();
                if (state.getValue(ShopStallBlock.THEME) != theme) ShopStallBlock.setTheme(level, pos, state, theme);
                for (com.ryouhei.VillageShop.Data.ShopData.ShopData d : shop.getAllShopItems()) {
                    if (d != null && items.size() < 3) items.add(d.getBaseItem());
                }
            });
        }
        be.updateDisplay(level, pos, state, shown[0], items);
    }

    /** 飾るものが変わったときだけ保存してクライアントに送る */
    private void updateDisplay(Level level, BlockPos pos, BlockState state, String name,
                               java.util.List<net.minecraft.world.item.ItemStack> items) {
        boolean same = name.equals(displayName) && items.size() == displayItems.size();
        for (int i = 0; same && i < items.size(); i++) {
            same = net.minecraft.world.item.ItemStack.isSameItemSameTags(items.get(i), displayItems.get(i));
        }
        if (same) return;
        displayName = name;
        displayItems.clear();
        displayItems.addAll(items);
        setChanged();
        level.sendBlockUpdated(pos, state, state, 3);
    }

    // ===== クライアントへの送信 =====

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    /** 屋台全体（横2×奥2×高さ3）が見えている間は描く */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition).inflate(2.5);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (npc != null) tag.putUUID("npc", npc);
        tag.putString("displayName", displayName);
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (net.minecraft.world.item.ItemStack s : displayItems) list.add(s.save(new CompoundTag()));
        tag.put("displayItems", list);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        npc = tag.hasUUID("npc") ? tag.getUUID("npc") : null;
        displayName = tag.getString("displayName");
        displayItems.clear();
        net.minecraft.nbt.ListTag list = tag.getList("displayItems", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) displayItems.add(net.minecraft.world.item.ItemStack.of(list.getCompound(i)));
    }
}
