package com.ryouhei.VillageShop.Block;

import com.ryouhei.VillageShop.Main;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, Main.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Main.MOD_ID);

    /** ショップ屋台（横2×奥1×高さ2。NPC・村人を1人入れられる） */
    public static final RegistryObject<Block> SHOP_STALL = BLOCKS.register("shop_stall", () -> new ShopStallBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F, 6.0F).sound(SoundType.WOOD).noOcclusion()
                    // つるしたランタンのところだけ光る
                    .lightLevel(s -> s.getValue(ShopStallBlock.PART) == StallPart.FRONT_LEFT_1 ? 13 : 0)));

    @SuppressWarnings("ConstantConditions")
    public static final RegistryObject<BlockEntityType<ShopStallBlockEntity>> SHOP_STALL_BE = BLOCK_ENTITIES.register("shop_stall",
            () -> BlockEntityType.Builder.of(ShopStallBlockEntity::new, SHOP_STALL.get()).build(null));

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        BLOCK_ENTITIES.register(bus);
    }
}
