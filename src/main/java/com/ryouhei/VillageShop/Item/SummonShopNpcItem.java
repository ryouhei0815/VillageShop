package com.ryouhei.VillageShop.Item;

import com.ryouhei.VillageShop.Data.ShopData.ShopBinding;
import com.ryouhei.VillageShop.Entity.ModEntities;
import com.ryouhei.VillageShop.Entity.ShopNpcEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Objects;

/**
 * ショップNPC（プレイヤーの見た目のMOB）を召喚するアイテム。
 * アイテムに名前を付けていれば、その名前を NPC の名前と shopName タグに設定する。
 */
public class SummonShopNpcItem extends Item {

    public SummonShopNpcItem() {
        super(new Properties());
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }

        ItemStack stack = context.getItemInHand();
        BlockPos clicked = context.getClickedPos();
        Direction face = context.getClickedFace();
        BlockState state = level.getBlockState(clicked);
        BlockPos spawnPos = state.getCollisionShape(level, clicked).isEmpty() ? clicked : clicked.relative(face);

        ShopNpcEntity npc = ModEntities.SHOP_NPC.get().spawn(serverLevel, stack, context.getPlayer(), spawnPos,
                MobSpawnType.SPAWN_EGG, true, !Objects.equals(clicked, spawnPos) && face == Direction.UP);

        if (npc != null) {
            // 召喚したプレイヤーの方を向く
            Player player = context.getPlayer();
            float yaw = player != null ? player.getYRot() + 180.0F : 0.0F;
            npc.setYRot(yaw);
            npc.setYBodyRot(yaw);
            npc.setYHeadRot(yaw);

            if (stack.hasCustomHoverName()) {
                String name = stack.getHoverName().getString();
                npc.setCustomName(stack.getHoverName());
                ShopBinding.setShopName(npc, name);
            }
        }
        return InteractionResult.CONSUME;
    }
}
