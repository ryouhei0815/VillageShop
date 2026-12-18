package com.ryouhei.VillageShop.Screen.Shop;

import com.ryouhei.VillageShop.Main;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

/**
 * ショップ画面の見た目（テーマ）。ショップごとに選べる。
 * テクスチャは textures/gui/shop/<id>/ に main.png（中央 230x132、商品 12x6）・side.png（プレビュー 64x132 @0,0 / 右パネル 76x132 @68,0）・
 * buttons.png（200x20 の 通常 / ホバー / 押せない）・dialog.png（セリフ枠 200x90 @0,0 / 顔の枠 68x68 @0,96）を置く。
 */
public enum ShopTheme implements net.minecraft.util.StringRepresentable {
    //        id          表示名               文字       見出し      補足       残りあり   上限       ボタン文字  押せない   選択枠
    WOOD("wood", "木の露店", 0x3A2410, 0x3A2410, 0x5A3A1A, 0x2A6E30, 0xA02020, 0xFFF4DC, 0xA09684, 0xFFE27A),
    VANILLA("vanilla", "バニラ", 0x404040, 0x404040, 0x606060, 0x206080, 0xA02020, 0xFFFFFF, 0xA0A0A0, 0xFFFF00),
    LUXURY("luxury", "高級店", 0xF2D98A, 0xF2D98A, 0xB9B3D6, 0x7FE0A0, 0xFF7070, 0xF7E7B0, 0x8A86A0, 0xFFE9A0),
    STONE("stone", "石レンガの店", 0x33302A, 0x33302A, 0x5A564C, 0x2E6FA8, 0xA02020, 0xFFFFFF, 0xA0A0A0, 0xFFF07A),
    CHERRY("cherry", "桜の茶屋", 0x6A2A36, 0x6A2A36, 0x7A3A48, 0x2E7A3E, 0xA01828, 0xFFFFFF, 0xB8A8AC, 0xFFFFFF),
    NETHER("nether", "ネザーの闇市", 0xFFB86A, 0xFFB86A, 0xD08A6A, 0x5FE0C0, 0xFF6A6A, 0xFFE2B0, 0x9A8A8C, 0xFF9A3A),
    PURPUR("purpur", "エンドのプルパー", 0x3E2650, 0x3E2650, 0x6A5A7A, 0x2E8A7A, 0xA02020, 0xFFFFFF, 0xB0A8B8, 0xE8F07A),
    COPPER("copper", "銅の工房", 0x5A2A16, 0x5A2A16, 0x8A5A40, 0x2F7D6A, 0xA02020, 0xFFFFFF, 0xB0AAA0, 0xFFD080),
    JUNGLE("jungle", "ジャングルのつた", 0x3A2A14, 0x3A2A14, 0x6A5A3A, 0x2F7D3B, 0xA02020, 0xFFFFFF, 0xB0B0A0, 0xC8F060),
    DESERT("desert", "砂漠の市場", 0x4A3410, 0x4A3410, 0x7A5E30, 0x2F6E5A, 0xA02020, 0xFFF8E8, 0xD0C4AA, 0xFFFFFF),
    CAVE("cave", "地下の深層岩", 0xE6E6EC, 0xE6E6EC, 0xA0A0AA, 0x7FD0FF, 0xFF7070, 0xFFFFFF, 0xA0A0A8, 0x5DECF5),
    ANCIENT("ancient", "古代都市", 0xD8F0F8, 0xD8F0F8, 0x8AA8B0, 0x29DFEB, 0xFF6A6A, 0xC8FAFF, 0x6A7078, 0x29DFEB),
    OCEAN("ocean", "海底神殿", 0xE8FFFA, 0xE8FFFA, 0xA8D8E0, 0xF0D070, 0xFF8080, 0xFFFFFF, 0x8AA8A4, 0xE8FFF8);

    public static final ShopTheme DEFAULT = WOOD;

    private final String id;
    private final String displayName;
    public final int text;
    public final int title;
    public final int sub;
    public final int ok;
    public final int ng;
    public final int buttonText;
    public final int buttonTextOff;
    public final int selection;
    public final ResourceLocation main;
    public final ResourceLocation side;
    public final ResourceLocation buttons;
    public final ResourceLocation dialog;

    ShopTheme(String id, String displayName, int text, int title, int sub, int ok, int ng,
              int buttonText, int buttonTextOff, int selection) {
        this.id = id;
        this.displayName = displayName;
        this.text = text;
        this.title = title;
        this.sub = sub;
        this.ok = ok;
        this.ng = ng;
        this.buttonText = buttonText;
        this.buttonTextOff = buttonTextOff;
        this.selection = selection;
        this.main = tex(id, "main");
        this.side = tex(id, "side");
        this.buttons = tex(id, "buttons");
        this.dialog = tex(id, "dialog");
    }

    private static ResourceLocation tex(String id, String name) {
        return new ResourceLocation(Main.MOD_ID, "textures/gui/shop/" + id + "/" + name + ".png");
    }

    public String getId() {
        return id;
    }

    /** ブロックの状態（屋台の見た目）に使う名前 */
    @Override
    public String getSerializedName() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public ShopTheme next() {
        ShopTheme[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    /** 不明な id は既定のテーマにする */
    public static ShopTheme byId(String id) {
        if (id != null) {
            String key = id.toLowerCase(Locale.ROOT);
            for (ShopTheme t : values()) {
                if (t.id.equals(key)) return t;
            }
        }
        return DEFAULT;
    }

    public static boolean isValidId(String id) {
        if (id == null) return false;
        for (ShopTheme t : values()) {
            if (t.id.equals(id)) return true;
        }
        return false;
    }
}
