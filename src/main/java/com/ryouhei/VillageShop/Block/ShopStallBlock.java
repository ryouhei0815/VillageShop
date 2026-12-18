package com.ryouhei.VillageShop.Block;

import com.ryouhei.VillageShop.Data.ShopData.ShopBinding;
import com.ryouhei.VillageShop.Data.ShopData.ShopEditorService;
import com.ryouhei.VillageShop.Entity.ShopNpcEntity;
import com.ryouhei.VillageShop.Event.Server.ServerEvents;
import com.ryouhei.VillageShop.Screen.Shop.ShopTheme;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * ショップ屋台。横2×奥2×高さ2.5（12ブロック）で1つ（手前の左下が本体）。
 * 手前の列はカウンター、奥の列は NPC が立つ場所（後ろに壁）、いちばん上は布の屋根。中に NPC・村人を1人入れられる。
 *
 * - リードで NPC・村人を連れてきて右クリック → 中に入る（OP のみ）
 * - スニーク＋素手で右クリック → 中から出す（OP のみ）
 * - それ以外で右クリック → 中の NPC のショップを開く
 * - 見た目は、中の NPC に紐づいたショップの見た目（テーマ）に合わせて変わる
 */
public class ShopStallBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final EnumProperty<StallPart> PART = EnumProperty.create("part", StallPart.class);
    public static final EnumProperty<ShopTheme> THEME = EnumProperty.create("theme", ShopTheme.class);

    // 当たり判定（正面が北のときのもの。向きに合わせて回す）
    private static final VoxelShape[] COUNTER = new VoxelShape[4];   // 手前・下の段
    private static final VoxelShape[] ROOF = new VoxelShape[4];      // 手前・上の段
    private static final VoxelShape[] WALL = new VoxelShape[4];      // 奥・下と中の段
    private static final VoxelShape[] WALL_ROOF = new VoxelShape[4]; // 奥・上の段

    static {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int i = d.get2DDataValue();
            COUNTER[i] = rotated(d, 0, 0, 2, 16, 14, 16);
            ROOF[i] = rotated(d, 0, 6, 0, 16, 8, 16);
            WALL[i] = rotated(d, 0, 0, 14, 16, 16, 16);
            WALL_ROOF[i] = Shapes.or(rotated(d, 0, 0, 14, 16, 6, 16), ROOF[i]);
        }
    }

    public ShopStallBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(PART, StallPart.FRONT_LEFT_0).setValue(THEME, ShopTheme.DEFAULT));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART, THEME);
    }

    // ===================== 位置の計算 =====================

    /** 正面から見て右の方向 */
    private static Direction right(BlockState state) {
        return state.getValue(FACING).getCounterClockWise();
    }

    /** 本体（手前の左下）から見た、その部分の位置 */
    private static BlockPos partPos(BlockPos master, BlockState state, StallPart part) {
        Direction back = state.getValue(FACING).getOpposite();
        return master.relative(right(state), part.x).relative(back, part.z).above(part.y);
    }

    /** どの部分からでも、本体（手前の左下）の位置 */
    public static BlockPos masterPos(BlockPos pos, BlockState state) {
        StallPart part = state.getValue(PART);
        Direction back = state.getValue(FACING).getOpposite();
        return pos.relative(right(state), -part.x).relative(back, -part.z).below(part.y);
    }

    private static BlockPos[] allParts(BlockPos master, BlockState state) {
        StallPart[] parts = StallPart.values();
        BlockPos[] list = new BlockPos[parts.length];
        for (int i = 0; i < parts.length; i++) list[i] = partPos(master, state, parts[i]);
        return list;
    }

    /** 中の NPC が立つ場所（横は真ん中、奥の列のカウンター寄り） */
    public static double[] npcSpot(BlockPos master, BlockState state) {
        Direction front = state.getValue(FACING);
        Direction r = right(state);
        double x = master.getX() + 0.5 + r.getStepX() * 0.5 - front.getStepX() * 0.95;
        double z = master.getZ() + 0.5 + r.getStepZ() * 0.5 - front.getStepZ() * 0.95;
        return new double[]{x, master.getY(), z};
    }

    /** 中の NPC を正面に向かせる */
    public static void faceFront(Mob mob, BlockState state) {
        float yaw = state.getValue(FACING).toYRot();
        mob.setYRot(yaw);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
    }

    /** 4つの部分すべての見た目を変える */
    public static void setTheme(Level level, BlockPos master, BlockState state, ShopTheme theme) {
        for (BlockPos p : allParts(master, state)) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof ShopStallBlock && s.getValue(THEME) != theme) {
                level.setBlock(p, s.setValue(THEME, theme), Block.UPDATE_CLIENTS);
            }
        }
    }

    // ===================== 設置・破壊 =====================

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction facing = ctx.getHorizontalDirection().getOpposite();
        BlockState state = defaultBlockState().setValue(FACING, facing);
        BlockPos pos = ctx.getClickedPos();
        Level level = ctx.getLevel();
        if (pos.getY() + 2 >= level.getMaxBuildHeight()) return null;
        for (BlockPos p : allParts(pos, state)) {
            if (!p.equals(pos) && !level.getBlockState(p).canBeReplaced(ctx)) return null;   // 置く場所がない
        }
        return state;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        for (StallPart part : StallPart.values()) {
            if (part == StallPart.FRONT_LEFT_0) continue;
            level.setBlock(partPos(pos, state, part), state.setValue(PART, part), Block.UPDATE_ALL);
        }
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // クリエイティブ以外で壊したら屋台を1つ落とす（12の部分のどれを壊しても1つ）
        if (!level.isClientSide && !player.getAbilities().instabuild) {
            popResource(level, pos, new ItemStack(this));
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (state.is(newState.getBlock())) {   // 見た目が変わっただけ
            super.onRemove(state, level, pos, newState, moved);
            return;
        }
        BlockPos master = masterPos(pos, state);
        if (!level.isClientSide) {
            // 中の NPC を外に出す
            if (level.getBlockEntity(master) instanceof ShopStallBlockEntity be) release(level, master, state, be);
        }
        super.onRemove(state, level, pos, newState, moved);
        // ほかの部分も消す
        if (!level.isClientSide) {
            for (BlockPos p : allParts(master, state)) {
                if (!p.equals(pos) && level.getBlockState(p).is(this)) {
                    level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
    }

    // ===================== 右クリック =====================

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        BlockPos master = masterPos(pos, state);
        BlockState masterState = level.getBlockState(master);
        if (!(level.getBlockEntity(master) instanceof ShopStallBlockEntity be) || !(masterState.getBlock() instanceof ShopStallBlock)) {
            return InteractionResult.PASS;
        }
        boolean canEdit = ShopEditorService.canEdit(sp);
        Entity inside = be.getNpcEntity();

        // リードでつないだ NPC・村人を中に入れる
        if (canEdit && inside == null) {
            List<Mob> leashed = level.getEntitiesOfClass(Mob.class, sp.getBoundingBox().inflate(10),
                    m -> m.getLeashHolder() == sp && (m instanceof ShopNpcEntity || m instanceof Villager));
            if (!leashed.isEmpty()) {
                store(level, master, masterState, be, leashed.get(0), sp);
                return InteractionResult.CONSUME;
            }
        }
        // スニーク＋素手 → 中から出す
        if (canEdit && sp.isShiftKeyDown() && sp.getMainHandItem().isEmpty()) {
            if (inside == null) {
                sp.displayClientMessage(Component.literal("屋台は空です").withStyle(ChatFormatting.GRAY), true);
            } else {
                release(level, master, masterState, be);
                sp.displayClientMessage(Component.literal(inside.getName().getString() + " を屋台から出しました").withStyle(ChatFormatting.YELLOW), true);
            }
            return InteractionResult.CONSUME;
        }
        // 中の NPC のショップを開く
        if (inside != null) {
            ServerEvents.openShopFor(sp, inside);
        } else {
            sp.displayClientMessage(Component.literal(canEdit
                    ? "空の屋台です（リードで村人・ショップNPCを連れてきて右クリックすると入ります）"
                    : "この屋台には誰もいません").withStyle(ChatFormatting.GRAY), true);
        }
        return InteractionResult.CONSUME;
    }

    /** NPC・村人を屋台に入れる（その場で動かないようにする） */
    private static void store(Level level, BlockPos master, BlockState state, ShopStallBlockEntity be, Mob mob, ServerPlayer player) {
        mob.dropLeash(true, !player.getAbilities().instabuild);
        mob.getPersistentData().putBoolean("stallPrevNoAi", mob.isNoAi());
        mob.setNoAi(true);
        double[] spot = npcSpot(master, state);
        mob.teleportTo(spot[0], spot[1], spot[2]);
        faceFront(mob, state);
        be.setNpc(mob.getUUID());
        String shopName = ShopBinding.getShopName(mob);
        player.displayClientMessage(Component.literal(mob.getName().getString() + " を屋台に入れました"
                + (shopName.isEmpty() ? "（ショップが紐づいていません）" : "")).withStyle(ChatFormatting.GREEN), true);
    }

    /** 中の NPC・村人を屋台の前に出す */
    private static void release(Level level, BlockPos master, BlockState state, ShopStallBlockEntity be) {
        Entity e = be.getNpcEntity();
        be.setNpc(null);
        if (e == null) return;
        Direction front = state.getValue(FACING);
        double[] spot = npcSpot(master, state);
        // カウンターと前の柱をこえて、屋台の外に出す
        e.teleportTo(spot[0] + front.getStepX() * 2.2, spot[1], spot[2] + front.getStepZ() * 2.2);
        if (e instanceof Mob mob) {
            mob.setNoAi(mob.getPersistentData().getBoolean("stallPrevNoAi"));
            mob.getPersistentData().remove("stallPrevNoAi");
        }
    }

    // ===================== 形 =====================

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        int i = state.getValue(FACING).get2DDataValue();
        StallPart part = state.getValue(PART);
        if (part.isBack()) return part.y == 2 ? WALL_ROOF[i] : WALL[i];
        return part.y == 0 ? COUNTER[i] : part.y == 2 ? ROOF[i] : Shapes.empty();
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Shapes.block();   // 選ぶ枠は1ブロック全体（クリックしやすいように）
    }

    /** 正面が北のときの箱（ピクセル）を、向きに合わせて回す */
    private static VoxelShape rotated(Direction d, double x1, double y1, double z1, double x2, double y2, double z2) {
        return switch (d) {
            case SOUTH -> Block.box(16 - x2, y1, 16 - z2, 16 - x1, y2, 16 - z1);
            case EAST -> Block.box(16 - z2, y1, x1, 16 - z1, y2, x2);
            case WEST -> Block.box(z1, y1, 16 - x2, z2, y2, 16 - x1);
            default -> Block.box(x1, y1, z1, x2, y2, z2);
        };
    }

    // ===================== ブロックエンティティ =====================

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == StallPart.FRONT_LEFT_0 ? new ShopStallBlockEntity(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlocks.SHOP_STALL_BE.get()) return null;
        return (l, p, s, be) -> ShopStallBlockEntity.serverTick(l, p, s, (ShopStallBlockEntity) be);
    }
}
