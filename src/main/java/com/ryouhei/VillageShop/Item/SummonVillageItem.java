package com.ryouhei.VillageShop.Item;

import com.ryouhei.VillageShop.Data.ShopData.ShopBinding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Objects;

public class SummonVillageItem extends Item {


    public SummonVillageItem() {
        super(new Properties());
    }

    @Override
    public InteractionResult useOn(UseOnContext pContext) {
        Level level = pContext.getLevel();
        if (!(level instanceof ServerLevel)) {
            return InteractionResult.SUCCESS;
        } else {
            ItemStack itemstack = pContext.getItemInHand();
            BlockPos blockpos = pContext.getClickedPos();
            Direction direction = pContext.getClickedFace();
            BlockState blockstate = level.getBlockState(blockpos);

            BlockPos blockpos1;
            if (blockstate.getCollisionShape(level, blockpos).isEmpty()) {
                blockpos1 = blockpos;
            } else {
                blockpos1 = blockpos.relative(direction);
            }

            EntityType<Villager> entitytype = EntityType.VILLAGER;
            Villager villager = entitytype.spawn((ServerLevel)level, itemstack, pContext.getPlayer(), blockpos1, MobSpawnType.SPAWN_EGG, true, !Objects.equals(blockpos, blockpos1) && direction == Direction.UP);

            if (villager != null) {
                // NoAIに設定
                villager.setNoAi(true);

                // サイレント（音を出さない）設定（オプション）
                villager.setSilent(true);
                villager.setYRot(0);
                villager.setYBodyRot(0);
                villager.setYHeadRot(0);
                // カスタム名を設定（オプション）
                villager.setCustomName(itemstack.getHoverName());
                // 名前を付けたアイテムなら、その名前のショップを紐づける（NBT: ForgeData.shopName）
                if (itemstack.hasCustomHoverName()) {
                    ShopBinding.setShopName(villager, itemstack.getHoverName().getString());
                }

            }

            return InteractionResult.CONSUME;
        }
    }
}
