package com.ryouhei.VillageShop.Data.ShopData;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.ryouhei.VillageShop.Main;
import net.minecraft.advancements.Advancement;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** 購入条件の判定と、コマンドの商品の実行（サーバー側） */
public class ShopExtrasService {
    /** コマンドを動かす権限。編集できる人（レベル2）と同じにして、それより強いことはできないようにする */
    private static final int COMMAND_LEVEL = ShopEditorService.PERMISSION_LEVEL;

    // ===== 購入条件 =====

    private static Advancement findAdvancement(MinecraftServer server, String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null ? null : server.getAdvancements().getAdvancement(key);
    }

    /** 条件を満たしていなければ、その説明。買えるなら null */
    public static Component lockReason(ServerPlayer player, ShopData data) {
        ShopExtras x = data.getExtras();
        if (!x.hasCondition()) return null;
        MutableComponent why = null;
        if (!x.advancement().isEmpty()) {
            Advancement adv = findAdvancement(player.server, x.advancement());
            if (adv == null || !player.getAdvancements().getOrStartProgress(adv).isDone()) {
                Component title = adv != null && adv.getDisplay() != null ? adv.getDisplay().getTitle() : Component.literal(x.advancement());
                why = Component.literal("進捗「").append(title).append("」を達成すると買えます");
            }
        }
        if (!x.tag().isEmpty() && !player.getTags().contains(x.tag())) {
            String text = "「" + x.tag() + "」の人だけが買えます";
            why = why == null ? Component.literal(text) : why.append("・" + text);
        }
        if (why == null) return null;
        return x.reason().isEmpty() ? why : Component.literal(x.reason());
    }

    // ===== コマンド =====

    private static String fill(String command, String playerName) {
        return command.replace("{player}", playerName);
    }

    /** 買った人として、商品のコマンドを times 回動かす */
    public static void runCommands(ServerPlayer player, String shopName, ShopData data, int times) {
        for (int n = 0; n < times; n++) {
            for (String command : data.getExtras().commands()) {
                CommandSourceStack source = player.createCommandSourceStack().withPermission(COMMAND_LEVEL).withSuppressedOutput();
                int result = player.server.getCommands().performPrefixedCommand(source, fill(command, player.getGameProfile().getName()));
                if (result <= 0) {
                    Main.LOGGER.warn("Shop command returned {}: shop={} slot={} player={} command={}",
                            result, shopName, data.getSlotNo(), player.getGameProfile().getName(), command);
                }
            }
        }
    }

    // ===== 設定の確認 =====

    /** 設定に間違いがあれば、その説明。なければ null */
    public static String check(MinecraftServer server, ShopExtras x) {
        if (!x.advancement().isEmpty() && findAdvancement(server, x.advancement()) == null) {
            return "進捗 '" + x.advancement() + "' はありません";
        }
        for (int i = 0; i < x.commands().size(); i++) {
            String error = checkCommand(server, x.commands().get(i));
            if (error != null) return "コマンド" + (i + 1) + "の間違い: " + error;
        }
        return null;
    }

    private static String checkCommand(MinecraftServer server, String command) {
        if (command.length() > ShopExtras.MAX_COMMAND_LENGTH) return ShopExtras.MAX_COMMAND_LENGTH + "文字までです";
        CommandSourceStack source = server.createCommandSourceStack().withPermission(COMMAND_LEVEL);
        ParseResults<CommandSourceStack> parsed = server.getCommands().getDispatcher().parse(fill(command, "Player"), source);
        CommandSyntaxException error = Commands.getParseException(parsed);
        if (error != null) return error.getMessage();
        return parsed.getContext().getLastChild().getCommand() == null ? "途中で終わっています" : null;
    }
}
