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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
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
 * - クリエイティブの OP が防具を持って右クリックすると着せられる（ハサミで右クリックすると全部外す）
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

    /** スキン変更ができるプレイヤーか（OP かクリエイティブ） */
    public static boolean canEdit(Player player) {
        return player.hasPermissions(2) || player.getAbilities().instabuild;
    }

    /** 防具の着脱ができるプレイヤーか（OP かつクリエイティブ） */
    public static boolean canEditArmor(Player player) {
        return player.hasPermissions(2) && player.getAbilities().instabuild;
    }

    /** このアイテムで NPC を編集できるプレイヤーか */
    public static boolean canUseEditItem(Player player, ItemStack stack) {
        if (stack.is(Items.PLAYER_HEAD)) return canEdit(player);
        return isNpcEditItem(stack) && canEditArmor(player);
    }

    /** NPC に着せられる防具アイテムか（プレイヤーの頭はスキン変更用なので除く） */
    public static boolean isWearable(ItemStack stack) {
        if (stack.isEmpty() || stack.is(Items.PLAYER_HEAD)) return false;
        return Mob.getEquipmentSlotForItem(stack).getType() == EquipmentSlot.Type.ARMOR;
    }

    /** この NPC 専用の操作に使うアイテムか（ShopEvents でショップを開く処理より優先させる） */
    public static boolean isNpcEditItem(ItemStack stack) {
        return stack.is(Items.PLAYER_HEAD) || stack.is(Items.SHEARS) || isWearable(stack);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!isNpcEditItem(stack)) {
            return super.mobInteract(player, hand);
        }
        if (!canUseEditItem(player, stack)) {
            return InteractionResult.PASS;
        }
        if (stack.is(Items.SHEARS) && !hasAnyArmor()) {
            return InteractionResult.PASS;
        }
        if (!this.level().isClientSide) {
            if (stack.is(Items.PLAYER_HEAD)) {
                applyHead(player, stack);
            } else if (stack.is(Items.SHEARS)) {
                removeAllArmor(player);
            } else {
                equipArmor(player, hand, stack);
            }
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide);
    }

    // ===== 防具 =====

    private boolean hasAnyArmor() {
        for (ItemStack armor : this.getArmorSlots()) {
            if (!armor.isEmpty()) return true;
        }
        return false;
    }

    /** 手に持った防具を着せる。すでに着ている防具はプレイヤーに返す（サーバー側） */
    private void equipArmor(Player player, InteractionHand hand, ItemStack stack) {
        EquipmentSlot slot = Mob.getEquipmentSlotForItem(stack);
        ItemStack old = this.getItemBySlot(slot);

        ItemStack toWear = stack.copyWithCount(1);
        // 倒されたときは着せた防具を必ずドロップする
        this.setItemSlotAndDropWhenKilled(slot, toWear);

        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
            if (!old.isEmpty()) {
                giveToPlayer(player, old);
            }
        }
        // 装備音は setItemSlot（onEquipItem）でバニラが鳴らす
        player.displayClientMessage(Component.literal(toWear.getHoverName().getString() + " を装備させました").withStyle(ChatFormatting.GREEN), true);
    }

    /** ハサミで右クリック → 防具をすべて外してプレイヤーに返す（サーバー側） */
    private void removeAllArmor(Player player) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() != EquipmentSlot.Type.ARMOR) continue;
            ItemStack armor = this.getItemBySlot(slot);
            if (armor.isEmpty()) continue;
            this.setItemSlot(slot, ItemStack.EMPTY);
            if (!player.getAbilities().instabuild) {
                giveToPlayer(player, armor);
            }
        }
        this.playSound(SoundEvents.ARMOR_EQUIP_GENERIC, 1.0F, 1.0F);
        player.displayClientMessage(Component.literal("防具を外しました").withStyle(ChatFormatting.YELLOW), true);
    }

    private static void giveToPlayer(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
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

    /**
     * リードでつながれているときは、持っている人のあとをついていく。
     * （ショップNPCは AI がないので、ふつうのリードでは引っぱられない。ショップ屋台まで連れていくため）
     */
    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || !isLeashed()) return;
        Entity holder = getLeashHolder();
        if (holder == null) return;
        double dist = distanceTo(holder);
        if (dist > 2.5) {
            double step = Math.min(dist - 2.5, 0.35);
            net.minecraft.world.phys.Vec3 dir = holder.position().subtract(position()).normalize();
            double nx = getX() + dir.x * step, nz = getZ() + dir.z * step;
            // 段差は持っている人の高さに合わせる
            double ny = getY() + Math.max(-0.5, Math.min(0.5, holder.getY() - getY()));
            setPos(nx, ny, nz);
            float yaw = (float) (net.minecraft.util.Mth.atan2(dir.z, dir.x) * (180F / Math.PI)) - 90F;
            setYRot(yaw);
            setYHeadRot(yaw);
            setYBodyRot(yaw);
        }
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
        // OP だけリードを付けられる（ショップ屋台に入れるため）
        return !isLeashed() && player.hasPermissions(2);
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
