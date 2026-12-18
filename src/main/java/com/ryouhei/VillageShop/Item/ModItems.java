package com.ryouhei.VillageShop.Item;


import com.ryouhei.VillageShop.Main;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Main.MOD_ID);

    public static final RegistryObject<Item> SPAWN_VILLAGER = ITEMS.register("spawn_villager", SummonVillageItem::new);

    public static final RegistryObject<Item> ROTATE_VILLAGER = ITEMS.register("rotate_villager", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> JOB_VILLAGER = ITEMS.register("job_changer", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> NAME_VILLAGER = ITEMS.register("name_changer", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> SPAWN_SHOP_NPC = ITEMS.register("spawn_shop_npc", SummonShopNpcItem::new);
    public static final RegistryObject<Item> SHOP_STALL = ITEMS.register("shop_stall",
            () -> new net.minecraft.world.item.BlockItem(com.ryouhei.VillageShop.Block.ModBlocks.SHOP_STALL.get(), new Item.Properties()));
    public static final RegistryObject<Item> INVINCIBLE_VILLAGER = ITEMS.register("invincible_changer", () -> new Item(new Item.Properties()));
    }
