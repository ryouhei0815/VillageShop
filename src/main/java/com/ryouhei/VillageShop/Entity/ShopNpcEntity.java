package com.ryouhei.VillageShop.Entity;

import com.mojang.authlib.GameProfile;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.SkullBlockEntity;

/**
 * プレイヤーと同じ見た目の、動かないショップ用MOB。
 * - AI なし・押されない・デスポーンしない
 * - クリエイティブのプレイヤーか /kill でしか倒せない
 * - OP がプレイヤーの頭を持って右クリックすると、その頭のスキンになる
 */
public class ShopNpcEntity extends PathfinderMob {

    /** スキン（GameProfile を NBT にしたもの。空ならデフォルトスキン） */
    private static final EntityDataAccessor<CompoundTag> DATA_SKIN =
            SynchedEntityData.defineId(ShopNpcEntity.class, EntityDataSerializers.COMPOUND_TAG);

    public ShopNpcEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setNoAi(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_SKIN, new CompoundTag());
    }

    // ===== スキン =====

    public CompoundTag getSkinTag() {
        return this.entityData.get(DATA_SKIN);
    }

    public void setSkinProfile(GameProfile profile) {
        CompoundTag tag = new CompoundTag();
        if (profile != null) {
            NbtUtils.writeGameProfile(tag, profile);
        }
        this.entityData.set(DATA_SKIN, tag);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(Items.PLAYER_HEAD)) {
            return super.mobInteract(player, hand);
        }
        if (!player.hasPermissions(2) && !player.getAbilities().instabuild) {
            return InteractionResult.PASS;
        }
        if (!this.level().isClientSide) {
            applyHead(player, stack);
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide);
    }

    /** プレイヤーの頭アイテムのスキンを適用する（サーバー側） */
    private void applyHead(Player player, ItemStack head) {
        GameProfile profile = null;
        CompoundTag tag = head.getTag();
        if (tag != null) {
            if (tag.contains("SkullOwner", Tag.TAG_COMPOUND)) {
                profile = NbtUtils.readGameProfile(tag.getCompound("SkullOwner"));
            } else if (tag.contains("SkullOwner", Tag.TAG_STRING) && !tag.getString("SkullOwner").isBlank()) {
                profile = new GameProfile(null, tag.getString("SkullOwner"));
            }
        }

        if (profile == null) {
            setSkinProfile(null);
            player.displayClientMessage(Component.literal("デフォルトのスキンに戻しました").withStyle(ChatFormatting.YELLOW), true);
            return;
        }

        if (profile.getProperties().containsKey("textures")) {
            setSkinProfile(profile);
            player.displayClientMessage(Component.literal(profile.getName() + " のスキンにしました").withStyle(ChatFormatting.GREEN), true);
        } else {
            // テクスチャ情報が無い頭は名前から取得する（取得後にメインスレッドで反映される）
            SkullBlockEntity.updateGameprofile(profile, resolved -> {
                if (this.isRemoved()) return;
                setSkinProfile(resolved);
                player.displayClientMessage(Component.literal(resolved.getName() + " のスキンにしました").withStyle(ChatFormatting.GREEN), true);
            });
        }
    }

    // ===== 動かない・倒れない =====

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        if (source.getEntity() instanceof Player p && p.getAbilities().instabuild) {
            return super.hurt(source, amount);
        }
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    // ===== 保存 =====

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("Skin", getSkinTag().copy());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Skin", Tag.TAG_COMPOUND)) {
            this.entityData.set(DATA_SKIN, tag.getCompound("Skin"));
        }
    }
}
