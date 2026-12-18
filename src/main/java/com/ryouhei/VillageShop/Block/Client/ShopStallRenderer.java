package com.ryouhei.VillageShop.Block.Client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.ryouhei.VillageShop.Block.ShopStallBlock;
import com.ryouhei.VillageShop.Block.ShopStallBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.List;

/**
 * ショップ屋台に、ショップ名（布の屋根のふちに）と、商品（カウンターの上に最大3つ）を描く。
 * 座標は「正面が北」の屋台の本体（手前の左下）のブロックを基準にしてから、向きに合わせて回す。
 * （本体から見て、右の列は x = -1、奥の列は z = +1）
 */
@OnlyIn(Dist.CLIENT)
public class ShopStallRenderer implements BlockEntityRenderer<ShopStallBlockEntity> {
    private final Font font;

    public ShopStallRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public void render(ShopStallBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (be.getLevel() == null) return;
        Direction facing = be.getBlockState().getValue(ShopStallBlock.FACING);
        float angle = switch (facing) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
        // カウンターの上の明るさ（屋台の中は暗くなりがちなので1つ上で測る）
        int light = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above());

        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-angle));
        pose.translate(-0.5, 0, -0.5);

        // ===== カウンターの上の商品 =====
        List<ItemStack> items = be.getDisplayItems();
        int n = items.size();
        for (int i = 0; i < n; i++) {
            double x = (i - (n - 1) / 2.0) * 0.55;   // 屋台の真ん中（x = 0）を中心に並べる
            pose.pushPose();
            pose.translate(x, 14 / 16.0 + 0.16, 0.55);
            pose.mulPose(Axis.YP.rotationDegrees(180));
            // ゆっくり左右に揺れる
            float t = (be.getLevel().getGameTime() + partialTick) / 20f;
            pose.mulPose(Axis.YP.rotationDegrees((float) Math.sin(t + i) * 12f));
            pose.scale(0.38f, 0.38f, 0.38f);
            Minecraft.getInstance().getItemRenderer().renderStatic(items.get(i), ItemDisplayContext.FIXED, light,
                    OverlayTexture.NO_OVERLAY, pose, buffers, be.getLevel(), (int) be.getBlockPos().asLong() + i);
            pose.popPose();
        }

        // ===== 屋根の前の看板のショップ名 =====
        String name = be.getDisplayName();
        if (!name.isEmpty()) {
            float s = 0.018f;
            FormattedCharSequence text = Component.literal(name).getVisualOrderText();
            int w = font.width(text);
            float maxW = 1.5f / s;   // 看板の幅に収める
            float fit = w > maxW ? maxW / w : 1f;
            pose.pushPose();
            pose.translate(0, 2 + 3.5 / 16.0, -2.8 / 16.0 - 0.01);
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.scale(s * fit, -s * fit, s * fit);
            font.drawInBatch8xOutline(text, -w / 2f, -4, 0xFFFFF4DC, 0xFF2A1A0A, pose.last().pose(), buffers, light);
            pose.popPose();
        }
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(ShopStallBlockEntity be) {
        return true;   // 屋台は本体のブロックより大きいので、本体が画面外でも描く
    }
}
