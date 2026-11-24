package com.ryouhei.VillageShop.Entity.Client;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.blaze3d.vertex.PoseStack;
import com.ryouhei.VillageShop.Entity.ShopNpcEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** ShopNpc をプレイヤーモデル＋頭のスキンで描画する */
@OnlyIn(Dist.CLIENT)
public class ShopNpcRenderer extends LivingEntityRenderer<ShopNpcEntity, PlayerModel<ShopNpcEntity>> {

    private record Skin(ResourceLocation texture, boolean slim) {}

    private static final Skin DEFAULT_SKIN = new Skin(DefaultPlayerSkin.getDefaultSkin(), false);
    private static final Map<String, Skin> CACHE = new HashMap<>();

    private final PlayerModel<ShopNpcEntity> wideModel;
    private final PlayerModel<ShopNpcEntity> slimModel;

    public ShopNpcRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        this.wideModel = this.model;
        this.slimModel = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        this.addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                context.getModelManager()));
        this.addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
        this.addLayer(new CustomHeadLayer<>(this, context.getModelSet(), context.getItemInHandRenderer()));
        this.addLayer(new ElytraLayer<>(this, context.getModelSet()));
    }

    @Override
    public void render(ShopNpcEntity entity, float entityYaw, float partialTicks, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        this.model = getSkin(entity).slim() ? slimModel : wideModel;
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(ShopNpcEntity entity) {
        return getSkin(entity).texture();
    }

    @Override
    protected void scale(ShopNpcEntity entity, PoseStack poseStack, float partialTick) {
        // プレイヤーと同じ大きさ
        poseStack.scale(0.9375F, 0.9375F, 0.9375F);
    }

    private static Skin getSkin(ShopNpcEntity entity) {
        CompoundTag tag = entity.getSkinTag();
        if (tag.isEmpty()) return DEFAULT_SKIN;
        String key = tag.toString();
        Skin cached = CACHE.get(key);
        if (cached != null) return cached;

        Skin skin = resolve(tag);
        CACHE.put(key, skin);
        return skin;
    }

    private static Skin resolve(CompoundTag tag) {
        GameProfile profile = NbtUtils.readGameProfile(tag);
        if (profile == null) return DEFAULT_SKIN;

        SkinManager skinManager = Minecraft.getInstance().getSkinManager();
        Map<MinecraftProfileTexture.Type, MinecraftProfileTexture> textures = skinManager.getInsecureSkinInformation(profile);
        MinecraftProfileTexture skinTexture = textures.get(MinecraftProfileTexture.Type.SKIN);
        if (skinTexture != null) {
            ResourceLocation location = skinManager.registerTexture(skinTexture, MinecraftProfileTexture.Type.SKIN);
            return new Skin(location, "slim".equals(skinTexture.getMetadata("model")));
        }

        UUID uuid = UUIDUtil.getOrCreatePlayerUUID(profile);
        return new Skin(DefaultPlayerSkin.getDefaultSkin(uuid), "slim".equals(DefaultPlayerSkin.getSkinModelName(uuid)));
    }
}
