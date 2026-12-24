package com.emberstar.endbounember.block;

import com.mojang.serialization.MapCodec;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.entity.Herobrine;
import com.emberstar.endbounember.entity.ModEntities;
import com.emberstar.endbounember.item.LifeStarItem;
import com.emberstar.endbounember.util.ExperienceUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 展示台：台面中心可放置任意物品并悬浮旋转展示，右键可取回。
 * <p>
 * 当周围的展示台摆成祭坛形状、且台面上放着星尘手绳时，右键中间的展示台
 * 会消耗 12 万点经验值，播放 40 秒的终幕仪式，最后把手绳替换为星尘光环。
 */
public class DisplayPedestalBlock extends BaseEntityBlock {
    public static final MapCodec<DisplayPedestalBlock> CODEC = simpleCodec(DisplayPedestalBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    /** 碰撞箱：底座与台面均为整格宽，高度到台面顶部 16 像素 */
    private static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 16.0D, 16.0D);

    /** 悬浮动画的生效距离：玩家在此范围内才推进动画，超出后动画冻结 */
    private static final double ANIMATION_RANGE = 48.0D;

    /** 汇聚粒子的星尘颜色（淡紫）：星尘光环仪式 */
    private static final Vector3f HALO_DUST_COLOR = new Vector3f(0.78F, 0.72F, 1.0F);
    /** 汇聚粒子的晨曦颜色（暖金色）：晨曦护符仪式 */
    private static final Vector3f AMULET_DUST_COLOR = new Vector3f(1.0F, 0.84F, 0.46F);
    /** 生命之星的浅绿与墨绿粒子，与八芒星及叶片使用相同配色。 */
    private static final Vector3f LIFE_STAR_DUST_COLOR = new Vector3f(173 / 255.0F, 232 / 255.0F, 161 / 255.0F);
    private static final Vector3f LIFE_STAR_DARK_DUST_COLOR = new Vector3f(27 / 255.0F, 96 / 255.0F, 70 / 255.0F);
    /** 海洋与虚空仪式分别使用蓝青、紫罗兰色星尘。 */
    private static final Vector3f OCEAN_STAR_DUST_COLOR = new Vector3f(0.15F, 0.78F, 0.95F);
    private static final Vector3f VOID_STAR_DUST_COLOR = new Vector3f(0.57F, 0.24F, 0.88F);
    /** 阿娜希塔以淡紫星尘为底，金色晨曦作为点缀。 */
    private static final Vector3f ANAHITA_DUST_COLOR = new Vector3f(0.86F, 0.75F, 1.0F);
    /** 一个粒子从环绕展示台飞到中心所需的 tick 数 */
    private static final int PARTICLE_TRAVEL_TICKS = 40;
    /** 每个环绕展示台同时存在的粒子数，越多轨迹越连贯但开销越大 */
    private static final int PARTICLES_PER_SOURCE = 4;

    public DisplayPedestalBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DisplayPedestalBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        return createTickerHelper(type, EndboundEmber.DISPLAY_PEDESTAL_BLOCK_ENTITY.get(),
                level.isClientSide ? DisplayPedestalBlock::clientTick : DisplayPedestalBlock::serverTick);
    }

    /**
     * 客户端推进悬浮动画。只有玩家进入 {@link #ANIMATION_RANGE} 格内才推进，
     * 玩家远离后动画停在原地，回来时从停住的位置继续，避免远处展示台持续消耗渲染开销。
     */
    private static void clientTick(Level level, BlockPos pos, BlockState state,
            DisplayPedestalBlockEntity pedestal) {
        if (level.getNearestPlayer(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                ANIMATION_RANGE, false) != null) {
            pedestal.advanceAnimation();
            if (pedestal.isRitualActive()) {
                if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.HEROBRINE) {
                    long elapsed = pedestal.getRitualElapsed(0);
                    if (elapsed >= 0 && elapsed < pedestal.getRitualDuration()) {
                        spawnNecroAmbience(level, pos, elapsed);
                    }
                } else if (pedestal.getRitualType() != DisplayPedestalBlockEntity.RitualType.HALO) {
                    spawnItemRitualParticles(level, pos, pedestal);
                }
            }
        }
    }

    /** 产物仪式的主题星尘流由客户端按同步时钟生成，与升起的核心始终对齐。 */
    private static void spawnItemRitualParticles(Level level, BlockPos pos, DisplayPedestalBlockEntity pedestal) {
        var type = pedestal.getRitualType();
        Vector3f color = dustColor(type);
        var accent = switch (type) {
            case LIFE_STAR, ENHANCED_LIFE_STAR, LIFE_HALO -> ParticleTypes.HAPPY_VILLAGER;
            case OCEAN_STAR -> ParticleTypes.NAUTILUS;
            case VOID_STAR -> ParticleTypes.PORTAL;
            // 晨曦护符补充暖色余烬；阿娜希塔用星尘微粒叠加金色尘埃。
            case AMULET -> ParticleTypes.FLAME;
            case ANAHITA -> ParticleTypes.ENCHANT;
            default -> ParticleTypes.END_ROD;
        };
        int elapsed = pedestal.getRitualElapsed(0);
        int swap = pedestal.getRitualType().swapTick();
        if (elapsed < 0 || elapsed >= pedestal.getRitualDuration() || (elapsed & 1) != 0) return;
        if (type == DisplayPedestalBlockEntity.RitualType.LIFE_HALO) {
            spawnLifeHaloRitualParticles(level, pos, pedestal, elapsed);
            return;
        }
        double cx = pos.getX() + 0.5D;
        double cz = pos.getZ() + 0.5D;
        if (elapsed >= swap) {
            // 成型后的星尘缓慢落下，密度随余辉衰减，不再从已经消耗的材料台吸取能量。
            double fade = 1.0D - (elapsed - swap) / (double) (pedestal.getRitualDuration() - swap);
            int count = (int) Math.ceil(3 * fade);
            for (int i = 0; i < count; i++) {
                double angle = level.random.nextDouble() * Math.PI * 2;
                double radius = level.random.nextDouble() * 3.2D * fade;
                level.addParticle(new DustParticleOptions(color, 0.85F), cx + Math.cos(angle) * radius,
                        pos.getY() + 2.0D + level.random.nextDouble() * 2.5D,
                        cz + Math.sin(angle) * radius, 0, -0.018D, 0);
            }
            return;
        }
        double charge = Math.min(1.0D, elapsed / (double) (swap - 20));
        double focusY = pos.getY() + 1.35D + 1.65D * charge * charge * (3 - 2 * charge);
        List<BlockPos> sources = pedestal.getAltarPedestals();
        if (type == DisplayPedestalBlockEntity.RitualType.LIFE_STAR
                || type == DisplayPedestalBlockEntity.RitualType.ENHANCED_LIFE_STAR) {
            // 生命之星保留八方向藤脉、叶冠和 320～480 tick 收束时序。
            double convergeProgress = Math.max(0.0D, Math.min(1.0D,
                    (elapsed - EndboundEmber.LIFE_STAR_RITUAL_CONVERGE_TICK)
                            / (double) (EndboundEmber.LIFE_STAR_RITUAL_QUIET_TICK - 20
                                    - EndboundEmber.LIFE_STAR_RITUAL_CONVERGE_TICK)));
            double curtainProgress = Math.max(0.0D, Math.min(1.0D,
                    (elapsed - EndboundEmber.LIFE_STAR_RITUAL_QUIET_TICK + 20) / 20.0D));
            float returnFade = (float) (1.0D
                    - curtainProgress * curtainProgress * (3.0D - 2.0D * curtainProgress));
            if (elapsed >= EndboundEmber.LIFE_STAR_RITUAL_QUIET_TICK || returnFade <= 0.001F) return;
            for (int i = 0; i < sources.size(); i++) {
                if (elapsed < 6 + i * 3) continue;
                if (returnFade < 1.0F && level.random.nextFloat() > returnFade) continue;
                BlockPos source = sources.get(i);
                double t = Math.floorMod(elapsed + i * 9, 56) / 56.0D;
                double inv = 1 - t;
                double x = inv * (source.getX() + 0.5D) + t * cx;
                double z = inv * (source.getZ() + 0.5D) + t * cz;
                double rootY = pos.getY() + 0.10D;
                double y;
                if (elapsed < 120) {
                    y = inv * (source.getY() + 1.42D) + t * rootY + Math.sin(t * Math.PI) * 0.08D;
                } else {
                    double arch = Math.sin(t * Math.PI) * 1.35D;
                    y = inv * (source.getY() + 1.42D) + t * focusY + arch;
                }
                Vector3f leafColor = (i & 1) == 0 ? LIFE_STAR_DARK_DUST_COLOR : color;
                level.addParticle(new DustParticleOptions(leafColor, 0.9F), x, y, z, 0, 0.004D, 0);
                if ((elapsed + i) % 4 == 0) {
                    level.addParticle(accent, x, y, z, 0, 0.008D, 0);
                }
            }
            // 叶片展开后，生命光点沿核心缓慢上升，并随八芒星与叶冠一起收拢。
            if (elapsed >= 120) {
                for (int i = 0; i < 2; i++) {
                    double angle = elapsed * 0.08D + i * Math.PI;
                    double closing = convergeProgress * convergeProgress * (3.0D - 2.0D * convergeProgress);
                    double radius = (0.75D - charge * 0.35D) * (1.0D - 0.72D * closing);
                    level.addParticle(accent, cx + Math.cos(angle) * radius,
                            pos.getY() + 0.45D + (elapsed % 60) / 60.0D * 2.0D,
                            cz + Math.sin(angle) * radius, 0, 0.01D, 0);
                }
            }
            return;
        }
        // 其他产物在末段保留一小段静默：外圈收束，等待诞生瞬间。
        if (elapsed >= swap - 16) return;
        for (int i = 0; i < sources.size(); i++) {
            if (elapsed < 12 + i * 5) continue;
            BlockPos source = sources.get(i);
            double t = Math.floorMod(elapsed + i * 7, 48) / 48.0D;
            double inv = 1 - t;
            double x = inv * source.getX() + t * pos.getX() + 0.5D;
            double z = inv * source.getZ() + t * pos.getZ() + 0.5D;
            double y = inv * (source.getY() + 1.4D) + t * focusY + Math.sin(t * Math.PI) * 1.8D;
            level.addParticle(new DustParticleOptions(color, 0.85F), x, y, z, 0, 0, 0);
            if ((elapsed & 3) == 0) level.addParticle(accent, x, y, z, 0, 0.006D, 0);
        }
        // 双螺旋星点围绕升起的核心向上攀升。
        for (int i = 0; i < 2; i++) {
            double angle = elapsed * 0.11D + i * Math.PI;
            double radius = 1.9D - charge * 1.25D;
            level.addParticle(accent, cx + Math.cos(angle) * radius,
                    pos.getY() + 0.35D + (elapsed % 70) / 70.0D * 3.8D,
                    cz + Math.sin(angle) * radius, 0, 0.012D, 0);
        }
    }

    private static void spawnLifeHaloRitualParticles(Level level, BlockPos pos,
            DisplayPedestalBlockEntity pedestal, int elapsed) {
        if (elapsed >= 500 && elapsed < 520) return;
        double cx = pos.getX() + 0.5D;
        double cz = pos.getZ() + 0.5D;
        if (elapsed >= 520) {
            double progress = (elapsed - 520) / 80.0D;
            int count = (int) Math.ceil(8.0D * (1.0D - progress));
            for (int i = 0; i < count; i++) {
                double angle = elapsed * 0.07D + i * Math.PI * 2.0D / count;
                double radius = 0.8D + progress * 8.2D;
                level.addParticle(new DustParticleOptions(LIFE_STAR_DUST_COLOR,
                                (float) (0.65D * (1.0D - progress))),
                        cx + Math.cos(angle) * radius, pos.getY() + 0.25D + progress * 0.7D,
                        cz + Math.sin(angle) * radius, Math.cos(angle) * 0.015D,
                        0.008D, Math.sin(angle) * 0.015D);
            }
            return;
        }
        if (elapsed < 80) {
            for (int i = 0; i < 3; i++) {
                double angle = elapsed * 0.13D + i * Math.PI * 2.0D / 3.0D;
                double radius = 3.8D + 0.6D * Math.sin(elapsed * 0.09D + i);
                level.addParticle(new DustParticleOptions(
                                (i & 1) == 0 ? LIFE_STAR_DARK_DUST_COLOR : LIFE_STAR_DUST_COLOR, 0.55F),
                        cx + Math.cos(angle) * radius, pos.getY() + 0.12D + (elapsed % 20) * 0.008D,
                        cz + Math.sin(angle) * radius, 0, 0.006D, 0);
            }
            return;
        }
        double fade = elapsed < 440 ? 1.0D : (500 - elapsed) / 60.0D;
        int spores = (int) Math.ceil(4.0D * fade);
        for (int i = 0; i < spores; i++) {
            double angle = elapsed * 0.035D + i * Math.PI * 0.5D;
            double radius = (4.6D + 0.4D * Math.sin(elapsed * 0.045D + i)) * fade;
            level.addParticle(new DustParticleOptions(LIFE_STAR_DUST_COLOR, (float) (0.6D * fade)),
                    cx + Math.cos(angle) * radius, pos.getY() + 0.25D + Math.floorMod(elapsed + i * 23, 80) * 0.012D,
                    cz + Math.sin(angle) * radius, 0, 0.012D, 0);
        }
    }

    /** 服务端负责仪式结算与关键音效；光环的连续演出由客户端按同步时钟绘制。 */
    private static void serverTick(Level level, BlockPos pos, BlockState state, DisplayPedestalBlockEntity pedestal) {
        if (!pedestal.isRitualActive()) {
            return;
        }
        DisplayPedestalBlockEntity.RitualType type = pedestal.getRitualType();
        long elapsed = level.getGameTime() - pedestal.getRitualStartTime();
        if (level instanceof ServerLevel serverLevel) {
            if (type == DisplayPedestalBlockEntity.RitualType.HEROBRINE) {
                if (elapsed < type.swapTick()) {
                    spawnSoulStreams(serverLevel, pos, pedestal, elapsed);
                    spawnSummonCharge(serverLevel, pos, elapsed, type.swapTick());
                }
            } else if (type == DisplayPedestalBlockEntity.RitualType.HALO) {
                playHaloRitualSounds(serverLevel, pos, elapsed);
            } else if (type == DisplayPedestalBlockEntity.RitualType.LIFE_HALO) {
                tickLifeHaloRitual(serverLevel, pos, elapsed);
            }
            // 产物仪式的连续粒子已统一交给客户端，避免重复绘制和逐粒子网络广播。
        }
        if (elapsed >= type.swapTick() && !pedestal.isRitualSwapped()) {
            pedestal.setRitualSwapped(true);
            if (type == DisplayPedestalBlockEntity.RitualType.HEROBRINE) {
                // 召唤：中心末影水晶与四角材料一并消耗，爆炸后 Herobrine 从法阵中心现身
                pedestal.setStoredItem(ItemStack.EMPTY);
                consumeAltarMaterials(level, pedestal);
                if (level instanceof ServerLevel serverLevel) {
                    spawnSummonBurst(serverLevel, pos);
                    summonHerobrine(serverLevel, pos);
                }
            } else {
                pedestal.setStoredItem(new ItemStack(product(type)));
                consumeAltarMaterials(level, pedestal);
                if (level instanceof ServerLevel serverLevel) {
                    if (type == DisplayPedestalBlockEntity.RitualType.HALO) {
                        serverLevel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.4F, 0.78F);
                    } else if (type != DisplayPedestalBlockEntity.RitualType.LIFE_HALO) {
                        // 让主题星盘的诞生环保持可见，避免通用爆炸烟团遮住产物。
                        serverLevel.sendParticles(new DustParticleOptions(dustColor(type), 1.2F),
                                pos.getX() + 0.5D, pos.getY() + 3.0D, pos.getZ() + 0.5D,
                                48, 0.35D, 0.35D, 0.35D, 0.06D);
                        serverLevel.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1.0F, 1.2F);
                    }
                }
            }
        }
        if (elapsed >= type.duration()) {
            pedestal.stopRitual();
        }
    }

    private static void tickLifeHaloRitual(ServerLevel level, BlockPos pos, long elapsed) {
        if ((elapsed >= 80 && elapsed <= 440 && elapsed % 40 == 0) || elapsed == 520) {
            Vec3 center = Vec3.atCenterOf(pos);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(center, center).inflate(9.0D),
                    entity -> entity.isAlive() && !entity.isSpectator()
                            && entity.distanceToSqr(center) <= 81.0D)) {
                if (target.getHealth() < target.getMaxHealth()) {
                    target.heal(2.0F);
                    level.sendParticles(ParticleTypes.HEART, target.getX(), target.getY(0.65D), target.getZ(),
                            2, 0.2D, 0.15D, 0.2D, 0.0D);
                }
                LifeStarItem.beginHealing(target);
            }
            growLifeHaloPlants(level, pos, elapsed == 520);
        }
        playLifeHaloRitualSounds(level, pos, elapsed);
    }

    /**
     * 生命光环仪式的阶段提示音，与客户端矢量演出的时钟一一对应：
     * 八芒星逐笔画完 → 8 个材料分 4 批射出光束 → 能量光球涌现汇入 → 核心凝聚 → 光环涌现与余韵。
     */
    private static void playLifeHaloRitualSounds(ServerLevel level, BlockPos pos, long elapsed) {
        if (elapsed >= 12 && elapsed <= 68 && (elapsed - 12) % 8 == 0) {
            // 八芒星每一笔的落笔提示，音高随绘制逐渐升高。
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.BLOCKS,
                    0.38F, 0.75F + (elapsed - 12) * 0.006F);
        } else if (elapsed == 86) {
            // 法阵闭合完成。
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.6F, 1.0F);
        } else if (elapsed == 120 || elapsed == 150 || elapsed == 180 || elapsed == 210) {
            // 材料台分 4 批射出光束，每批音高上扬，听感上能区分出批次推进。
            float step = (elapsed - 120) / 30F;
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS,
                    0.55F + step * 0.12F, 0.88F + step * 0.16F);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.BLOCKS,
                    0.32F, 1.0F + step * 0.2F);
        } else if (elapsed == 80 || elapsed == 200 || elapsed == 320 || elapsed == 400) {
            // 地面涟漪向外扩张并治疗生物时的柔和生长提示。
            level.playSound(null, pos, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 0.3F, 0.9F);
        } else if (elapsed == 250) {
            // 能量光球开始从四周涌现。
            level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.55F, 1.0F);
        } else if (elapsed > 260 && elapsed < 470 && (elapsed - 260) % 24 == 0) {
            // 光球汇入核心的细碎提示，音高循环起伏。
            float phase = ((elapsed - 260) / 24) % 4;
            level.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS,
                    0.28F, 0.75F + phase * 0.09F);
        } else if (elapsed == 460) {
            // 进入凝聚阶段。
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.5F, 1.15F);
            level.playSound(null, pos, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 0.4F, 1.1F);
        } else if (elapsed == 500) {
            // 凝聚完成前最后的蓄力提示。
            level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.65F, 1.2F);
        } else if (elapsed == 520) {
            // 被替换瞬间与星辰光环保持同一音效，不用 starlight 的入水感音色。
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.4F, 0.78F);
        } else if (elapsed == 540 || elapsed == 565 || elapsed == 590) {
            // 光环涌现后的余韵，音量递减。
            float fade = (elapsed - 520) / 80F;
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS,
                    0.7F * (1 - fade), 1.35F - fade * 0.25F);
        }
    }

    private static void growLifeHaloPlants(ServerLevel level, BlockPos center, boolean bloom) {
        List<BlockPos> candidates = new ArrayList<>();
        for (int dx = -9; dx <= 9; dx++) {
            for (int dz = -9; dz <= 9; dz++) {
                if (dx * dx + dz * dz > 81 || (Math.abs(dx) <= 3 && Math.abs(dz) <= 3)) continue;
                for (int dy = -1; dy <= 1; dy++) {
                    candidates.add(center.offset(dx, dy, dz));
                }
            }
        }
        for (int i = candidates.size() - 1; i > 0; i--) {
            int other = level.random.nextInt(i + 1);
            BlockPos saved = candidates.get(i);
            candidates.set(i, candidates.get(other));
            candidates.set(other, saved);
        }
        int changed = 0;
        int planted = 0;
        int changeLimit = bloom ? 24 : 12;
        int plantLimit = bloom ? 6 : 3;
        for (BlockPos target : candidates) {
            if (changed >= changeLimit) break;
            if (isLifeHaloPlantProtected(level, target)) continue;
            BlockState state = level.getBlockState(target);
            if (state.hasBlockEntity() || level.getBlockEntity(target) != null) continue;
            BlockState replacement;
            boolean newPlant = false;
            if (state.is(Blocks.WHEAT) || state.is(Blocks.CARROTS)
                    || state.is(Blocks.POTATOES) || state.is(Blocks.BEETROOTS)) {
                CropBlock crop = (CropBlock) state.getBlock();
                if (crop.isMaxAge(state)) continue;
                replacement = crop.getStateForAge(crop.getAge(state) + 1);
            } else {
                if (planted >= plantLimit || !state.isAir() || !state.getFluidState().isEmpty()
                        || level.random.nextInt(20) != 0) continue;
                BlockPos above = target.above();
                BlockPos below = target.below();
                BlockState ground = level.getBlockState(below);
                if (!level.getBlockState(above).isAir() || !level.getFluidState(above).isEmpty()
                        || !(ground.is(Blocks.DIRT) || ground.is(Blocks.GRASS_BLOCK))
                        || ground.hasBlockEntity() || level.getBlockEntity(below) != null
                        || level.getMaxLocalRawBrightness(target) < 8) continue;
                replacement = switch (level.random.nextInt(5)) {
                    case 0 -> Blocks.DANDELION.defaultBlockState();
                    case 1 -> Blocks.POPPY.defaultBlockState();
                    case 2 -> Blocks.AZURE_BLUET.defaultBlockState();
                    default -> Blocks.SHORT_GRASS.defaultBlockState();
                };
                if (!replacement.canSurvive(level, target)) continue;
                newPlant = true;
            }
            if (level.setBlock(target, replacement, Block.UPDATE_CLIENTS)) {
                changed++;
                if (newPlant) planted++;
                level.sendParticles(newPlant ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.COMPOSTER,
                        target.getX() + 0.5D, target.getY() + 0.45D, target.getZ() + 0.5D,
                        2, 0.18D, 0.15D, 0.18D, 0.0D);
            }
        }
    }

    private static boolean isLifeHaloPlantProtected(ServerLevel level, BlockPos target) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos column = target.offset(dx, 0, dz);
                if (!level.hasChunkAt(column)) return true;
                for (int dy = -2; dy <= 2; dy++) {
                    if (level.getBlockState(column.offset(0, dy, 0)).getBlock() instanceof DisplayPedestalBlock) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** 音效覆盖完整的星图展开与终幕收束，最后 40 tick 不再叠加新节拍。 */
    private static void playHaloRitualSounds(ServerLevel level, BlockPos pos, long elapsed) {
        if (elapsed >= 16 && elapsed <= 112 && (elapsed - 16) % 12 == 0) {
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.BLOCKS,
                    0.42F, 0.7F + (elapsed - 16) * 0.0075F);
        } else if (elapsed == 140 || elapsed == 220 || elapsed == 300) {
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS,
                    0.75F, 0.8F + (elapsed - 140) / 300F);
        } else if (elapsed == 410 || elapsed == 480) {
            level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS,
                    0.8F, elapsed == 410 ? 0.8F : 1.15F);
        } else if (elapsed == 510 || elapsed == 550 || elapsed == 590) {
            float fade = (elapsed - 510) / 120F;
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS,
                    0.8F * (1 - fade), 1.35F - fade);
        }
    }

    /** 仪式产物 */
    private static Item product(DisplayPedestalBlockEntity.RitualType type) {
        return switch (type) {
            case AMULET -> EndboundEmber.DAWN_AMULET.get();
            case ANAHITA -> EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get();
            case LIFE_STAR -> EndboundEmber.LIFE_STAR.get();
            case ENHANCED_LIFE_STAR -> EndboundEmber.ENHANCED_LIFE_STAR.get();
            case LIFE_HALO -> EndboundEmber.LIFE_HALO.get();
            case OCEAN_STAR -> EndboundEmber.OCEAN_STAR.get();
            case VOID_STAR -> EndboundEmber.VOID_STAR.get();
            default -> EndboundEmber.STARDUST_WITCH_HALO.get();
        };
    }

    /** 仪式粒子配色 */
    private static Vector3f dustColor(DisplayPedestalBlockEntity.RitualType type) {
        return switch (type) {
            case AMULET -> AMULET_DUST_COLOR;
            case ANAHITA -> ANAHITA_DUST_COLOR;
            case LIFE_STAR, ENHANCED_LIFE_STAR, LIFE_HALO -> LIFE_STAR_DUST_COLOR;
            case OCEAN_STAR -> OCEAN_STAR_DUST_COLOR;
            case VOID_STAR -> VOID_STAR_DUST_COLOR;
            default -> HALO_DUST_COLOR;
        };
    }

    /** 仪式完成瞬间：清空环绕展示台上被消耗的虚无星尘，让仪式材料与手绳一同消失 */
    private static void consumeAltarMaterials(Level level, DisplayPedestalBlockEntity center) {
        for (BlockPos source : center.getAltarPedestals()) {
            if (level.getBlockEntity(source) instanceof DisplayPedestalBlockEntity pedestal) {
                pedestal.setStoredItem(ItemStack.EMPTY);
            }
        }
    }

    /** 汇聚粒子：从每个环绕展示台上方沿拱形曲线流向中心 */
    private static void spawnConvergingParticles(ServerLevel level, BlockPos center,
            DisplayPedestalBlockEntity pedestal, long elapsed, Vector3f color) {
        List<BlockPos> sources = pedestal.getAltarPedestals();
        if (sources.isEmpty()) {
            return;
        }
        double cx = center.getX() + 0.5D;
        double cy = center.getY() + 1.35D;
        double cz = center.getZ() + 0.5D;
        for (int i = 0; i < sources.size(); i++) {
            BlockPos source = sources.get(i);
            double sx = source.getX() + 0.5D;
            double sy = source.getY() + 1.45D;
            double sz = source.getZ() + 0.5D;
            // 控制点抬到两端之上，让轨迹呈拱形而不是直线
            double px = (sx + cx) * 0.5D;
            double py = Math.max(sy, cy) + 1.4D;
            double pz = (sz + cz) * 0.5D;
            // 每个源点错开相位，形成连续不断的星尘流
            for (int k = 0; k < PARTICLES_PER_SOURCE; k++) {
                int phase = (int) ((elapsed + i * 5L + k * (PARTICLE_TRAVEL_TICKS / PARTICLES_PER_SOURCE))
                        % PARTICLE_TRAVEL_TICKS);
                double t = phase / (double) PARTICLE_TRAVEL_TICKS;
                double inv = 1.0D - t;
                double x = inv * inv * sx + 2.0D * inv * t * px + t * t * cx;
                double y = inv * inv * sy + 2.0D * inv * t * py + t * t * cy;
                double z = inv * inv * sz + 2.0D * inv * t * pz + t * t * cz;
                level.sendParticles(new DustParticleOptions(color, 0.9F),
                        x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
                if (k == 0) {
                    level.sendParticles(ParticleTypes.END_ROD,
                            x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
                }
            }
        }
    }

    /** 完成瞬间的烟花式爆发：闪光、爆炸环、四散的星尘与火花 */
    private static void spawnBurstParticles(ServerLevel level, BlockPos pos, Vector3f color) {
        double cx = pos.getX() + 0.5D;
        double cy = pos.getY() + 1.35D;
        double cz = pos.getZ() + 0.5D;
        level.sendParticles(ParticleTypes.FLASH, cx, cy, cz, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, cx, cy, cz, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        level.sendParticles(ParticleTypes.FIREWORK, cx, cy, cz, 120, 0.15D, 0.15D, 0.15D, 0.45D);
        level.sendParticles(ParticleTypes.END_ROD, cx, cy, cz, 80, 0.2D, 0.2D, 0.2D, 0.35D);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, cx, cy, cz, 60, 0.3D, 0.3D, 0.3D, 0.5D);
        level.sendParticles(new DustParticleOptions(color, 1.8F),
                cx, cy, cz, 90, 0.4D, 0.4D, 0.4D, 0.25D);
    }

    /** 法阵底纹交给客户端矢量渲染，此处仅按同步时钟每 4 tick 补充少量中央氛围粒子。 */
    private static void spawnNecroAmbience(Level level, BlockPos pos, long elapsed) {
        if (elapsed % 4 != 0) return;
        double cx = pos.getX() + 0.5D;
        double cz = pos.getZ() + 0.5D;
        for (int i = 0; i < 2; i++) {
            level.addParticle(ParticleTypes.SOUL,
                    cx + level.random.nextGaussian() * 0.12D,
                    pos.getY() + 1.1D + level.random.nextGaussian() * 0.25D,
                    cz + level.random.nextGaussian() * 0.12D,
                    level.random.nextGaussian() * 0.01D,
                    level.random.nextGaussian() * 0.01D,
                    level.random.nextGaussian() * 0.01D);
            level.addParticle(ParticleTypes.ASH,
                    cx + level.random.nextGaussian() * 0.85D,
                    pos.getY() + 0.35D + level.random.nextGaussian() * 0.05D,
                    cz + level.random.nextGaussian() * 0.85D,
                    level.random.nextGaussian() * 0.01D,
                    level.random.nextGaussian() * 0.01D,
                    level.random.nextGaussian() * 0.01D);
        }
    }

    /** 四角下界之星的能量沿拱形轨迹汇向中心 */
    private static void spawnSoulStreams(ServerLevel level, BlockPos pos, DisplayPedestalBlockEntity pedestal,
            long elapsed) {
        List<BlockPos> sources = pedestal.getAltarPedestals();
        if (sources.isEmpty()) {
            return;
        }
        double cx = pos.getX() + 0.5D;
        double cy = pos.getY() + 1.3D;
        double cz = pos.getZ() + 0.5D;
        for (int i = 0; i < sources.size(); i++) {
            BlockPos source = sources.get(i);
            double sx = source.getX() + 0.5D;
            double sy = source.getY() + 1.45D;
            double sz = source.getZ() + 0.5D;
            // 控制点抬到两端之上，让轨迹呈拱形而不是直线
            double px = (sx + cx) * 0.5D;
            double py = Math.max(sy, cy) + 1.2D;
            double pz = (sz + cz) * 0.5D;
            for (int k = 0; k < PARTICLES_PER_SOURCE; k++) {
                int phase = (int) ((elapsed + i * 5L + k * (PARTICLE_TRAVEL_TICKS / PARTICLES_PER_SOURCE))
                        % PARTICLE_TRAVEL_TICKS);
                double t = phase / (double) PARTICLE_TRAVEL_TICKS;
                double inv = 1.0D - t;
                double x = inv * inv * sx + 2.0D * inv * t * px + t * t * cx;
                double y = inv * inv * sy + 2.0D * inv * t * py + t * t * cy;
                double z = inv * inv * sz + 2.0D * inv * t * pz + t * t * cz;
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
                if (k == 0) {
                    level.sendParticles(ParticleTypes.SOUL, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
                }
            }
        }
    }

    /** 汇聚到中心的能量球：越接近召唤时刻越亮、越密，最后 5 秒伴随充能音效 */
    private static void spawnSummonCharge(ServerLevel level, BlockPos pos, long elapsed, int summonTick) {
        double progress = elapsed / (double) summonTick;
        double cx = pos.getX() + 0.5D;
        double cy = pos.getY() + 1.3D;
        double cz = pos.getZ() + 0.5D;
        int count = 1 + (int) (progress * 14.0D);
        double spread = 0.45D * (1.0D - progress * 0.75D);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, cx, cy, cz,
                count, spread, spread * 0.6D, spread, 0.01D);
        level.sendParticles(ParticleTypes.SOUL, cx, cy, cz,
                Math.max(1, count / 2), spread, spread, spread, 0.0D);
        if (summonTick - elapsed <= 100 && elapsed % 20 == 0) {
            level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS,
                    1.0F, 0.7F + (float) progress * 0.8F);
        }
    }

    /** 召唤瞬间：闪光、爆炸粒子与爆炸音效 */
    private static void spawnSummonBurst(ServerLevel level, BlockPos pos) {
        double cx = pos.getX() + 0.5D;
        double cy = pos.getY() + 1.2D;
        double cz = pos.getZ() + 0.5D;
        level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.4F, 0.7F);
        level.playSound(null, pos, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.0F, 1.0F);
        level.sendParticles(ParticleTypes.FLASH, cx, cy, cz, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, cx, cy, cz, 2, 0.6D, 0.3D, 0.6D, 0.0D);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, cx, cy, cz, 160, 0.9D, 0.7D, 0.9D, 0.35D);
        level.sendParticles(ParticleTypes.SOUL, cx, cy, cz, 120, 1.2D, 0.9D, 1.2D, 0.25D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, cx, cy, cz, 60, 1.0D, 0.6D, 1.0D, 0.05D);
    }

    /** 在法阵中心生成 Herobrine */
    private static void summonHerobrine(ServerLevel level, BlockPos pos) {
        Herobrine herobrine = ModEntities.HEROBRINE.get().create(level);
        if (herobrine == null) {
            return;
        }
        herobrine.moveTo(pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D,
                level.getRandom().nextFloat() * 360.0F, 0.0F);
        // 仪式召唤的 Boss 不因距离过远被自然清除
        herobrine.setPersistenceRequired();
        // 仪式路径不会走 finalizeSpawn，这里手动抽取词条轮换起点
        herobrine.rollStartingTitle();
        level.addFreshEntity(herobrine);
    }

    /** 手持物品右键：空台放入物品；台面是手绳时尝试仪式；台面是祭坛材料时拦截；其余取回 */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof DisplayPedestalBlockEntity pedestal)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        if (pedestal.isRitualActive()) {
            return ItemInteractionResult.SUCCESS;
        }
        ItemStack stored = pedestal.getStoredItem();
        if (stored.isEmpty()) {
            if (stack.isEmpty()) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            ItemStack toStore = stack.copyWithCount(1);
            pedestal.setStoredItem(toStore);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 1.0F);
            return ItemInteractionResult.SUCCESS;
        }
        // 祭坛已完整：右键任意一处展示台都按中心启动仪式，环绕位上的材料也不允许取回
        if (RitualAltar.find(level, pos).ok()) {
            tryStartRitual(level, pos, player);
            return ItemInteractionResult.SUCCESS;
        }
        // 台面放着仪式核心（星尘手绳 / 拂晓附魔书 / 晨曦护符 / 末影水晶）：无论手持什么都只尝试启动仪式
        if (RitualAltar.isCore(stored)) {
            // 末影水晶与晨曦护符在祭坛不完整时允许直接取回，避免被卡在台面上拿不下来
            if (!tryStartRitual(level, pos, player) && canTakeBackWhenIncomplete(stored)) {
                takeBack(level, pos, player, pedestal);
            }
            return ItemInteractionResult.SUCCESS;
        }
        // 已有物品时右键取回
        takeBack(level, pos, player, pedestal);
        return ItemInteractionResult.SUCCESS;
    }

    /** 空手右键：台面是手绳时尝试仪式；台面是祭坛材料时拦截取回；其余情况取回物品 */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof DisplayPedestalBlockEntity pedestal) || pedestal.getStoredItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        // 仪式进行中不允许取回任何物品
        if (pedestal.isRitualActive()) {
            return InteractionResult.SUCCESS;
        }
        ItemStack stored = pedestal.getStoredItem();
        // 祭坛已完整：右键任意一处展示台都按中心启动仪式，环绕位上的材料也不允许取回
        if (RitualAltar.find(level, pos).ok()) {
            tryStartRitual(level, pos, player);
            return InteractionResult.SUCCESS;
        }
        // 台面放着仪式核心：尝试启动仪式
        if (RitualAltar.isCore(stored)) {
            if (!tryStartRitual(level, pos, player) && canTakeBackWhenIncomplete(stored)) {
                takeBack(level, pos, player, pedestal);
            }
            return InteractionResult.SUCCESS;
        }
        takeBack(level, pos, player, pedestal);
        return InteractionResult.SUCCESS;
    }

    /** 仅在祭坛结构完整时启动仪式。 */
    private static boolean tryStartRitual(Level level, BlockPos pos, Player player) {
        RitualAltar.Result result = RitualAltar.find(level, pos);
        if (!result.ok()) {
            return false;
        }
        RitualAltar.Match match = result.match();
        if (match.definition().type() == DisplayPedestalBlockEntity.RitualType.HALO
                && !RitualAltar.haloLocationValid(level, match.center())) {
            player.displayClientMessage(
                    Component.translatable("block.endbound_ember.display_pedestal.halo_location_requirement"), true);
            return false;
        }
        if (!(level.getBlockEntity(match.center()) instanceof DisplayPedestalBlockEntity centerPedestal)) {
            return false;
        }
        startRitual(level, match.center(), player, centerPedestal, match.pedestals(),
                match.definition().type());
        return true;
    }

    /** 启动仪式；光环仪式需要扣除经验，晨曦护符仪式不消耗经验 */
    private static void startRitual(Level level, BlockPos pos, Player player, DisplayPedestalBlockEntity pedestal,
            List<BlockPos> altar, DisplayPedestalBlockEntity.RitualType type) {
        if (type == DisplayPedestalBlockEntity.RitualType.HALO && !player.getAbilities().instabuild) {
            // 部分命令或编辑器只修改等级而不同步 totalExperience，按等级换算兜底
            int available = ExperienceUtil.availableExperience(player);
            if (available < EndboundEmber.HALO_RITUAL_EXPERIENCE_COST) {
                player.displayClientMessage(
                        Component.translatable("block.endbound_ember.display_pedestal.not_enough_experience"), true);
                return;
            }
            // 先把可能滞后的总经验校正为真实可用值，再精确扣除
            player.totalExperience = available;
            consumeExperience(player, EndboundEmber.HALO_RITUAL_EXPERIENCE_COST);
        }
        pedestal.startRitual(level.getGameTime(), altar, type);
        // 包括生命光环在内，所有仪式启动时都给出明确的开场提示音，避免玩家误以为摆放错误。
        level.playSound(null, pos, EndboundEmber.HALO_RITUAL.get(), SoundSource.BLOCKS, 1.0F,
                type == DisplayPedestalBlockEntity.RitualType.LIFE_HALO ? 1.12F : 1.0F);
        if (level instanceof ServerLevel serverLevel) {
            if (type == DisplayPedestalBlockEntity.RitualType.LIFE_HALO) {
                serverLevel.sendParticles(new DustParticleOptions(LIFE_STAR_DUST_COLOR, 1.2F),
                        pos.getX() + 0.5D, pos.getY() + 0.9D, pos.getZ() + 0.5D,
                        48, 3.8D, 0.25D, 3.8D, 0.02D);
            } else {
                serverLevel.sendParticles(
                        type == DisplayPedestalBlockEntity.RitualType.HEROBRINE
                                ? ParticleTypes.SOUL_FIRE_FLAME
                                : ParticleTypes.END_ROD,
                        pos.getX() + 0.5D, pos.getY() + 1.2D, pos.getZ() + 0.5D,
                        60, 1.2D, 0.4D, 1.2D, 0.05D);
            }
        }
        if (type == DisplayPedestalBlockEntity.RitualType.HALO && player instanceof ServerPlayer serverPlayer) {
            var server = serverPlayer.getServer();
            if (server != null) {
                var advancement = server.getAdvancements().get(EndboundEmber.STARDUST_BLESSING_ADVANCEMENT);
                if (advancement != null) {
                    serverPlayer.getAdvancements().award(advancement, EndboundEmber.STARDUST_BLESSING_CRITERION);
                }
            }
        }
    }

    /**
     * 精确扣除经验值。
     *
     * <p>{@code Player#giveExperiencePoints} 传入负数时，进度条会被一次性减去
     * {@code cost / getXpNeededForNextLevel()}，随后 while 循环逐点借位扣等级，
     * 实际会一直扣到经验见底，而不是只扣指定数值。这里改为直接结算总经验，
     * 再按原版公式回推等级与进度。</p>
     */
    private static void consumeExperience(Player player, int cost) {
        int remaining = player.totalExperience - cost;
        player.experienceLevel = 0;
        player.experienceProgress = 0.0F;
        player.totalExperience = 0;
        player.giveExperiencePoints(remaining);
    }

    /** 祭坛不完整时仍允许取回的仪式核心物品。 */
    private static boolean canTakeBackWhenIncomplete(ItemStack stored) {
        return stored.is(Items.NETHER_STAR) || stored.is(Items.END_CRYSTAL)
                || stored.is(Items.CONDUIT) || stored.is(Items.CHORUS_FRUIT)
                || stored.is(EndboundEmber.LIFE_STAR.get())
                || stored.is(EndboundEmber.ENHANCED_LIFE_STAR.get())
                || stored.is(EndboundEmber.DAWN_AMULET.get())
                || stored.is(EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get());
    }

    private static void takeBack(Level level, BlockPos pos, Player player, DisplayPedestalBlockEntity pedestal) {
        ItemStack stored = pedestal.getStoredItem();
        if (stored.isEmpty()) {
            return;
        }
        pedestal.setStoredItem(ItemStack.EMPTY);
        if (!player.getInventory().add(stored)) {
            player.drop(stored, false);
        }
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8F, 1.0F);
    }

    /** 方块被破坏时把展示中的物品掉落出来，避免物品丢失 */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof DisplayPedestalBlockEntity pedestal) {
                ItemStack stored = pedestal.getStoredItem();
                if (!stored.isEmpty()) {
                    Containers.dropItemStack(level, pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D, stored);
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
