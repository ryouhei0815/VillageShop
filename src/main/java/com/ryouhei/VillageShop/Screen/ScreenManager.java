package com.ryouhei.VillageShop.Screen;

import com.ryouhei.VillageShop.Screen.Shop.ShopContainer;
import com.ryouhei.VillageShop.Screen.Shop.ShopScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;


@OnlyIn(Dist.CLIENT)
public class ScreenManager {




    public static void shopUI(){
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.setScreen(new ShopScreen(
                    new ShopContainer(0, minecraft.player.getInventory()),
                    minecraft.player.getInventory(),
                    Component.literal("Shop")
            ));

        }
    }



    public static void ProtectUI(){
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {

            Minecraft.getInstance().particleEngine.createTrackingEmitter(minecraft.player, ParticleTypes.TOTEM_OF_UNDYING, 30);
            minecraft.player.level().playLocalSound(minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ(), SoundEvents.TOTEM_USE, minecraft.player.getSoundSource(), 1.0F, 1.0F, false);
            Minecraft.getInstance().gameRenderer.displayItemActivation(new ItemStack(Items.TOTEM_OF_UNDYING));
        }
    }


}
