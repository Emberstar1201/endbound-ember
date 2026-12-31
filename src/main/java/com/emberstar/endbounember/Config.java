package com.emberstar.endbounember;

import java.util.List;
import java.util.Locale;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec.Builder SERVER_BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec.Builder CLIENT_BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue TALENT_WEB_INITIAL_POINTS = SERVER_BUILDER
            .comment("Initial talent points granted when a player's talent data is first initialized (default 20).",
                    "The center node is always active and costs no points; other nodes cost 5 points each.",
                    "0 grants only the center node. Existing saved point totals are preserved.")
            .defineInRange("talentWebInitialPoints", 20, 0, 1000000);

    /** 时光光环时钟的时间来源，配置界面里以按钮形式循环切换 */
    public enum TimeHaloMode implements TranslatableEnum {
        /** 系统时：跟随电脑时钟 */
        REAL,
        /** 游戏时：跟随世界昼夜 */
        GAME;

        @Override
        public Component getTranslatedName() {
            return Component.translatable(
                    "endbound_ember.configuration.timeHaloMode." + name().toLowerCase(Locale.ROOT));
        }
    }

    public static final ModConfigSpec.EnumValue<TimeHaloMode> TIME_HALO_MODE = BUILDER
            .comment("Clock display time source: REAL (system clock) or GAME (world time).")
            .defineEnum("timeHaloMode", TimeHaloMode.REAL);

    // 时光光环技能的作用范围（区块半径）：变慢与暂停都以玩家所在区块为中心
    public static final ModConfigSpec.IntValue TIME_HALO_SKILL_CHUNK_RADIUS = BUILDER
            .comment("Maximum radius in chunks for the slow and stop skills (1-8).",
                    "The radius is measured from the wearer. Smaller values reduce server load.")
            .defineInRange("timeHaloSkillChunkRadius", 3, 1, 8);

    /** 时间变慢时实体的速度倍率（0.05-0.95） */
    public static final ModConfigSpec.DoubleValue TIME_HALO_SLOW_FACTOR = BUILDER
            .comment("Movement speed multiplier inside the slowed area (0.05-0.95). Lower values mean slower movement.")
            .defineInRange("timeHaloSlowFactor", 0.25D, 0.05D, 0.95D);

    // ===== 星尘光环主动技能「万象归零」 =====

    /** 领域球体半径（格）：以准星落点为球心，侵蚀、牵引与终结伤害均按球体计算 */
    public static final ModConfigSpec.IntValue STARDUST_HALO_VOID_RADIUS = BUILDER
            .comment("Stardust Halo active skill — 'Void Erasure' spherical radius in blocks (4-16, default 8).",
                    "Erosion, attraction and final damage all affect a sphere around the target point.")
            .defineInRange("stardustHaloVoidRadius", 8, 4, 16);

    /** 领域持续时间（刻）：默认 1200 tick = 60 秒 */
    public static final ModConfigSpec.IntValue STARDUST_HALO_VOID_DURATION = BUILDER
            .comment("Stardust Halo 'Void Erasure' duration in ticks (200-2400, default 1200 = 60s).")
            .defineInRange("stardustHaloVoidDuration", 1200, 200, 2400);

    /** 技能冷却（刻）：默认 1200 tick = 60 秒 */
    public static final ModConfigSpec.IntValue STARDUST_HALO_VOID_COOLDOWN = BUILDER
            .comment("Stardust Halo 'Void Erasure' cooldown in ticks (200-7200, default 1200 = 60s).")
            .defineInRange("stardustHaloVoidCooldown", 1200, 200, 7200);

    /** 每 tick 侵蚀伤害：忽略护甲、抗性和抗性药水 */
    public static final ModConfigSpec.DoubleValue STARDUST_HALO_VOID_DPS = BUILDER
            .comment("万象归零每刻侵蚀伤害（0.05-10.0，默认 2.0）。",
                    "绕过护甲、抗性和原版受伤冷却；默认每秒请求 40 点伤害，仍接受伤害事件与其他减免。",
                    "已有配置不会被新默认值覆盖，请按需修改 stardustHaloVoidDps。")
            .defineInRange("stardustHaloVoidDps", 2.0D, 0.05D, 10.0D);

    /** 结束时结算伤害倍率：按累积侵蚀算一个额外冲击 */
    public static final ModConfigSpec.DoubleValue STARDUST_HALO_VOID_FINAL_MULTIPLIER = BUILDER
            .comment("万象归零结束时的结算倍率（0.0-3.0，默认 1.0）。",
                    "按侵蚀实际消耗的生命值与吸收生命值累计；设为 0 仅禁用终结伤害，不关闭坍缩演出。")
            .defineInRange("stardustHaloVoidFinalMultiplier", 1.0D, 0.0D, 3.0D);

    // 更好的附魔台机制开关：悬停显示完整结果，三档分别提供 3/5/8 个附魔，候选不足时按实际数量。
    public static final ModConfigSpec.BooleanValue BETTER_LUCK_ENCHANTMENT = BUILDER
            .comment("Enable better enchanting table mechanics and show each row's full result on hover.",
                    "The three rows provide 3/5/8 enchantments respectively, or the actual number available if there are too few candidates.")
            .define("betterLuckEnchantment", true);

    // 万灵之主夺走玩家装备时，这些物品 ID 会被放过（精妙背包模组的背包始终安全）
    public static final ModConfigSpec.ConfigValue<List<? extends String>> HEROBRINE_PLUNDER_PROTECTED = BUILDER
            .comment("Item IDs that Herobrine's Myriad Lord title will never plunder.",
                    "Items from the sophisticatedbackpacks mod are always protected.")
            .defineListAllowEmpty("herobrinePlunderProtected", List.of(), () -> "", Config::validateItemName);

    /** 仅限制玩家附近野外丧尸娘补刷的脚部最高 Y，包含该高度；不影响溺尸娘及其他生成来源。 */
    public static final ModConfigSpec.IntValue ZOMBIE_GIRL_NATURAL_SPAWN_MAX_Y = BUILDER
            .comment("仅控制玩家附近野外丧尸娘补刷的脚部最高 Y，包含该高度（默认 100，即允许 Y=100）。",
                    "不影响溺尸娘、战斗增援、营地、刷怪蛋、命令或转换生成。")
            .defineInRange("zombieGirlNaturalSpawnMaxY", 100, -64, 319);

    /** 亡灵少女（丧尸娘/溺尸娘）野外自动补刷总开关，仅服务器配置生效。 */
    public static final ModConfigSpec.BooleanValue UNDEAD_GIRL_NATURAL_SPAWN_ENABLED = SERVER_BUILDER
            .comment("Enable the natural replenishment spawner for wild zombie girls.",
                    "Disabling stops natural spawning only; tamed girls, camps, combat reinforcements and spawn eggs are unaffected.")
            .define("undeadGirlNaturalSpawnEnabled", true);

    /** 补刷检查间隔（刻）：每轮检查只轮询处理一名玩家，间隔越大服务器负担越低。 */
    public static final ModConfigSpec.IntValue UNDEAD_GIRL_SPAWN_INTERVAL_TICKS = SERVER_BUILDER
            .comment("Ticks between natural spawn checks (40-7200, default 200).",
                    "Each check rotates through one player, so larger values reduce server load.")
            .defineInRange("undeadGirlSpawnIntervalTicks", 200, 40, 7200);

    /** 每名玩家周围 96 格内允许存在的野生亡灵少女总数上限，0 表示关闭自然补刷。 */
    public static final ModConfigSpec.IntValue UNDEAD_GIRL_MAX_NEARBY = SERVER_BUILDER
            .comment("Maximum wild zombie girls within 96 blocks of a player (0-32, default 8).",
                    "0 disables natural spawning. Tamed girls are not counted.")
            .defineInRange("undeadGirlMaxNearby", 8, 0, 32);

    /** 默认不占用敌对刷怪名额；开启后恢复原版计数规则，允许少女占名额的伪和平玩法。 */
    public static final ModConfigSpec.BooleanValue UNDEAD_GIRL_COUNT_TOWARD_MOB_CAP = SERVER_BUILDER
            .comment("让丧尸娘、溺尸娘参与原版刷怪上限统计。默认关闭。",
                    "关闭时：她们不占用敌对生物刷怪名额，不能靠堆积她们压制自然刷怪。",
                    "开启后：恢复原版计数规则，允许占名额的伪和平玩法；被原版持久化规则排除的个体仍不计数。",
                    "仅影响刷怪计数，不改变实体标签、AI、捕捉及现有消失规则；不影响人类少女。")
            .define("undeadGirlCountTowardMobCap", false);

    /** 加速火把总开关 */
    public static final ModConfigSpec.BooleanValue ACCELERATOR_TORCH_ENABLED = BUILDER
            .comment("Enable the accelerator torch.",
                    "It speeds up random ticks and block entities inside its radius, including campfire cooking and modded machines that use standard server-side block entity ticks.",
                    "Machines that rely on absolute-time checks or independent schedulers need their own compatibility; not every modded machine is guaranteed to accelerate.")
            .define("acceleratorTorchEnabled", true);

    /** 加速火把作用半径（水平与垂直方向都是该格数） */
    public static final ModConfigSpec.IntValue ACCELERATOR_TORCH_RADIUS = BUILDER
            .comment("Radius of the accelerator torch in blocks (1-8).",
                    "Larger radii cost more server time because the whole volume is scanned every tick.")
            .defineInRange("acceleratorTorchRadius", 4, 1, 8);

    /** 加速倍率：2 表示范围内以两倍速度推进随机刻与方块实体 */
    public static final ModConfigSpec.IntValue ACCELERATOR_TORCH_SPEED = BUILDER
            .comment("Speed multiplier inside the accelerator torch radius (1-8).",
                    "1 disables acceleration entirely.")
            .defineInRange("acceleratorTorchSpeed", 2, 1, 8);

    /** Him Boss 战背景音乐总开关 */
    public static final ModConfigSpec.BooleanValue HEROBRINE_BOSS_MUSIC_ENABLED = BUILDER
            .comment("Play the boss battle music while players stay inside the music radius.")
            .define("herobrineBossMusicEnabled", true);

    /** 保持背景音乐生效的半径（格）；玩家逃离该范围就停止播放 */
    public static final ModConfigSpec.DoubleValue HEROBRINE_BOSS_MUSIC_RANGE = BUILDER
            .comment("Radius in blocks that keeps the boss music playing (8-256).",
                    "Leaving this radius stops the music, and coming back restarts it.")
            .defineInRange("herobrineBossMusicRange", 64.0D, 8.0D, 256.0D);

    /** 背景音乐音量 */
    public static final ModConfigSpec.DoubleValue HEROBRINE_BOSS_MUSIC_VOLUME = BUILDER
            .comment("Volume of the boss music (0.0-1.0).")
            .defineInRange("herobrineBossMusicVolume", 1.0D, 0.0D, 1.0D);

    /**
     * 兜底循环时长（秒）。
     * <p>正常情况下会自动解析导入的 OGG 时长来循环；只有解析失败（文件缺失或格式不对）时才使用该值。</p>
     */
    public static final ModConfigSpec.IntValue HEROBRINE_BOSS_MUSIC_LOOP_SECONDS = BUILDER
            .comment("Fallback loop length in seconds (10-3600).",
                    "The track duration is normally read from the OGG file itself.",
                    "This value is only used when the file is missing or cannot be parsed.")
            .defineInRange("herobrineBossMusicLoopSeconds", 180, 10, 3600);

    /** C 键放大：按住放大键时缩小视野，键位可在按键绑定里修改。 */
    public static final ModConfigSpec.BooleanValue ZOOM_ENABLED = BUILDER
            .comment("放大：按住放大键（默认 C，可在按键绑定里修改）时拉近视野。")
            .define("zoomEnabled", true);

    /** 放大后的视野倍率：0.25 约等于 4 倍放大，1.0 表示不放大。 */
    public static final ModConfigSpec.DoubleValue ZOOM_FOV_MULTIPLIER = BUILDER
            .comment("放大后的视野倍率，数值越小放得越大（0.05-1.0）。0.25 约等于 4 倍放大，1.0 表示不放大。")
            .defineInRange("zoomFovMultiplier", 0.25D, 0.05D, 1.0D);

    /** 放大过渡动画：开启后按住与松开时视野平滑变化。 */
    public static final ModConfigSpec.BooleanValue ZOOM_TRANSITION_ENABLED = BUILDER
            .comment("放大过渡动画：按住或松开放大键时平滑过渡视野；关闭后立即切换。")
            .define("zoomTransitionEnabled", true);

    /** 放大过渡速度：每帧靠近目标倍率的比例，越大越干脆。 */
    public static final ModConfigSpec.DoubleValue ZOOM_TRANSITION_SPEED = BUILDER
            .comment("放大过渡速度，每帧靠近目标倍率的比例（0.02-1.0）。数值越大响应越快。")
            .defineInRange("zoomTransitionSpeed", 0.35D, 0.02D, 1.0D);

    /** 玩家移动机制总开关：关闭后下面三项全部不生效。 */
    public static final ModConfigSpec.BooleanValue MOVEMENT_TWEAKS_ENABLED = BUILDER
            .comment("玩家移动机制总开关，关闭后惯性滑行、落地连跳与空中控制增强全部失效。")
            .define("movementTweaksEnabled", true);

    /** 风踏涟漪：陆地与水面移动能力总开关，玩家可通过按键临时启用。 */
    public static final ModConfigSpec.BooleanValue WIND_RIPPLE_ENABLED = BUILDER
            .comment("允许玩家使用风踏涟漪按键（默认数字键盘 7）启用陆地与水面移动加速。")
            .define("windRippleEnabled", true);

    public static final ModConfigSpec.BooleanValue DEEP_SEA_RIPPLE_ENABLED = BUILDER
            .comment("Enable underwater movement speed and 90% slower oxygen loss.")
            .define("deepSeaRippleEnabled", true);

    public static final ModConfigSpec.BooleanValue FEATHER_WING_ENABLED = BUILDER
            .comment("Prevent damage from flying into walls.")
            .define("featherWingEnabled", true);

    public static final ModConfigSpec.BooleanValue SMOKELESS_DASH_ENABLED = BUILDER
            .comment("Enable gliding thrust without fireworks.")
            .define("smokelessDashEnabled", true);

    /** 惯性滑行：松开方向键或落地后保留水平速度，缓慢减速。 */
    public static final ModConfigSpec.BooleanValue MOVEMENT_MOMENTUM_GLIDE = BUILDER
            .comment("惯性滑行：疾跑中松开方向键或跳跃落地后，保留水平速度继续滑行并缓慢减速。")
            .define("movementMomentumGlide", true);

    /** 落地连跳：即将落地时按下跳跃键立刻再次起跳，保留水平速度。 */
    public static final ModConfigSpec.BooleanValue MOVEMENT_BUNNY_HOP = BUILDER
            .comment("落地连跳：滞空下落且即将接触地面时按下跳跃键，可立刻再次起跳并保留大部分水平速度。")
            .define("movementBunnyHop", true);

    /** 多段跳：落地后重置空中追加跳次数。 */
    public static final ModConfigSpec.BooleanValue MULTI_JUMP_ENABLED = BUILDER
            .comment("多段跳：允许玩家在空中按跳跃键追加起跳。")
            .define("multiJumpEnabled", true);

    public static final ModConfigSpec.IntValue MULTI_JUMP_EXTRA_JUMPS = BUILDER
            .comment("多段跳追加次数：地面起跳后允许追加的空中跳跃次数（0至5次）。")
            .defineInRange("multiJumpExtraJumps", 2, 0, 5);

    /** 空中控制增强：空中方向输入转向更顺滑。 */
    public static final ModConfigSpec.BooleanValue MOVEMENT_AIR_CONTROL = BUILDER
            .comment("空中控制增强：滞空时按方向键可以更顺滑地改变移动方向。")
            .define("movementAirControl", true);

    /** 空中桥接：在空中按原版使用键辅助放置邻接方块。 */
    public static final ModConfigSpec.BooleanValue BEDROCK_BRIDGING_ENABLED = BUILDER
            .comment("空中桥接：在空中按住使用键时，辅助向脚下桥接放置手持方块。")
            .define("bedrockBridgingEnabled", true);

    /** 墙跳：空中按住可重绑按键并贴近墙面时向上弹开。 */
    public static final ModConfigSpec.BooleanValue WALL_JUMP_ENABLED = BUILDER
            .comment("墙跳：在空中按住墙跳键（默认 Shift，可在按键绑定中修改）并贴近墙面时向上弹开。")
            .define("wallJumpEnabled", true);

    /** 移动光源：手持会发光的方块时脚下自动亮起一圈光。 */
    public static final ModConfigSpec.BooleanValue MOVING_LIGHT_ENABLED = BUILDER
            .comment("移动光源：手持火把、荧石等会发光的方块时，脚下会自动亮起一圈光，走开后熄灭。")
            .define("movingLightEnabled", true);

    /** 剑右键格挡：手持剑按住右键进入格挡，正面伤害减半。 */
    public static final ModConfigSpec.BooleanValue SWORD_BLOCKING_ENABLED = BUILDER
            .comment("剑右键格挡：手持剑按住右键进入格挡姿态，正面受到的伤害减半。")
            .define("swordBlockingEnabled", true);

    /** 钢筋铁骨：默认按 R 朝准心突进；默认 3 层、每 12 秒恢复 1 层，点亮探索最终天赋「绝处逢生」后 8 层、每 5 秒恢复 1 层。 */
    public static final ModConfigSpec.BooleanValue FLYWHEEL_DASH_ENABLED = BUILDER
            .comment("钢筋铁骨：按冲刺键（默认 R，可在按键绑定中修改）朝准心高速突进，期间免疫伤害并可穿过生物；陆地冲刺 15 格，空中冲刺 30 格。默认最多储存三次，每 12 秒恢复一层；点亮探索最终天赋「绝处逢生」后最多八次，每 5 秒恢复一层，陆地冲刺 22.5 格，空中冲刺 45 格。")
            .define("flywheelDashEnabled", true);

    /** 更好的村民交易总开关。 */
    public static final ModConfigSpec.BooleanValue BETTER_VILLAGER_TRADING = BUILDER
            .comment("启用劫掠与僵尸围城胜利后的永久村庄折扣、稀有愚者村民（每 1~2 游戏日自动补货）、加快补货与职业方块丢失回退机制。")
            .define("betterVillagerTrading", true);

    /** 更好的铁砧机制总开关。 */
    public static final ModConfigSpec.BooleanValue ANVIL_MECHANICS_ENABLED = BUILDER
            .comment("启用免费改名、免税铁砧（解除过于昂贵限制并把费用封顶到 anvilMaxLevelCost）并大幅降低铁砧损耗概率。")
            .define("anvilMechanicsEnabled", true);

    /** 免税铁砧：更好的铁砧机制开启时，铁砧单次操作的费用与扣费封顶为该经验等级；仅服务器配置。 */
    public static final ModConfigSpec.IntValue ANVIL_MAX_LEVEL_COST = SERVER_BUILDER
            .comment("铁砧单次操作的最高要求经验等级（1-100，默认 30）。",
                    "开启更好的铁砧机制后不再受原版 40 级过于昂贵限制；所需费用超过该值时，界面显示与实际扣费都按该值计算。仅服务器配置生效。")
            .defineInRange("anvilMaxLevelCost", 30, 1, 100);

    /** 原版矿脉扩张总开关：在原有生成之外追加额外矿脉，并让浅层钻石、下界远古残骸更容易遇到。 */
    public static final ModConfigSpec.BooleanValue ORE_VEIN_EXPANSION_ENABLED = BUILDER
            .comment("Vanilla ore vein expansion: add extra ore passes on top of vanilla generation.",
                    "Ores become more common without being extremely dense, shallow diamond veins appear,",
                    "and ancient debris in the Nether becomes less rare.")
            .define("oreVeinExpansionEnabled", true);

    /** 允许从快捷栏和主背包触发图腾。 */
    public static final ModConfigSpec.BooleanValue INVENTORY_TOTEM_ENABLED = BUILDER
            .comment("Allow totems in the player's inventory to activate without being held.")
            .define("inventoryTotemEnabled", true);

    /** 主手快捷栏物品损坏后自动换入同类完好物品。 */
    public static final ModConfigSpec.BooleanValue AUTO_REPLACE_ENABLED = BUILDER
            .comment("Replace a broken main-hand hotbar item with an undamaged item of the same type from inventory.")
            .define("autoReplaceEnabled", true);

    public static final ModConfigSpec.IntValue ENCHANTING_REFRESH_LIMIT = SERVER_BUILDER
            .comment("Maximum refreshes per enchanting row in an enchantment cycle. Zero disables refreshing.")
            .defineInRange("enchantingRefreshLimit", 3, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue ENCHANTING_REFRESH_LAPIS_COST = SERVER_BUILDER
            .comment("Additional lapis lazuli taken from the enchanting table per refresh.")
            .defineInRange("enchantingRefreshLapisCost", 1, 0, 64);
    public static final ModConfigSpec.IntValue ENCHANTING_REFRESH_LEVEL_COST = SERVER_BUILDER
            .comment("Additional experience levels (not points) charged per refresh.")
            .defineInRange("enchantingRefreshLevelCost", 1, 0, Integer.MAX_VALUE);

    /** 连锁挖矿耐久保护：成功破坏额外方块后固定逐点扣 32 点而非 64 点；仅由服务器配置文件控制。 */
    public static final ModConfigSpec.BooleanValue CHAIN_MINING_DURABILITY_PROTECTION = SERVER_BUILDER
            .comment("After at least one additional block is broken, charge 32 durability points instead of 64, one point per call. Unbreaking and Made in China may reduce the actual loss. Server config only.")
            .define("chainMiningDurabilityProtection", true);

    /** 耐久 HUD 客户端显示开关。 */
    public static final ModConfigSpec.BooleanValue DURABILITY_HUD_ENABLED = CLIENT_BUILDER
            .comment("在物品栏上方分左右两列显示装备与双手物品的剩余耐久：左列头盔、胸甲、主手，右列护腿、靴子、副手。")
            .define("durabilityHudEnabled", true);

    /** 低耐久提示音开关。 */
    public static final ModConfigSpec.BooleanValue DURABILITY_HUD_WARNING_SOUND = CLIENT_BUILDER
            .comment("装备或手持物品的耐久首次低于 20% 与 5% 时各播放一次提示音。")
            .define("durabilityHudWarningSound", true);

    /** 伤害飘字开关。 */
    public static final ModConfigSpec.BooleanValue DAMAGE_NUMBERS_ENABLED = CLIENT_BUILDER
            .comment("受击时在实体头顶显示向上漂浮淡出的伤害数字，暴击时数字变红并放大。")
            .define("damageNumbersEnabled", true);

    /** 模组高清化总开关：统一启用已完成的 64×64 贴图资源。 */
    public static final ModConfigSpec.BooleanValue HIGH_RESOLUTION_FLAME_PARTICLES = CLIENT_BUILDER
            .comment("模组高清化（正在制作中）：开启后使用已完成的 64×64 高清贴图，目前包含火焰粒子、加速火把、生命之星、终界之星、海洋之星、星辉之星与黎明之箭（含箭实体）。")
            .define("highResolutionFlameParticles", false);

    /** 右下角时间显示开关。 */
    public static final ModConfigSpec.BooleanValue CLOCK_HUD_ENABLED = CLIENT_BUILDER
            .comment("在屏幕右下角以 24 小时制显示当前游戏内的时、分、秒。")
            .define("clockHudEnabled", true);

    public static final ModConfigSpec.BooleanValue CLASSIC_BAR_ENABLED = CLIENT_BUILDER
            .comment("Replace vanilla health, armor, food, air and mount icons with Classic Bar-style bars.",
                    "Disabling restores the original GUI layers. Other HUDs are unchanged.")
            .define("classicBarEnabled", true);

    public static final ModConfigSpec.BooleanValue CLASSIC_BAR_SHOW_VALUES = CLIENT_BUILDER
            .comment("Show numeric values inside Classic Bar HUD bars.")
            .define("classicBarShowValues", true);

    public static final ModConfigSpec.IntValue CLASSIC_BAR_Y_OFFSET = CLIENT_BUILDER
            .comment("Move Classic Bar HUD bars upward from their normal position, in GUI pixels.")
            .defineInRange("classicBarYOffset", 0, 0, 200);

    /** 鞘翅滑翔转向时的镜头与玩家模型侧倾视觉。 */
    public static final ModConfigSpec.BooleanValue ELYTRA_ROLL_ENABLED = CLIENT_BUILDER
            .comment("鞘翅滑翔时的转向侧倾视觉效果（镜头与玩家模型同步 banking）。",
                    "可能对前庭敏感者、晕车晕3D人群引发眩晕、恶心或呕吐，如有不适请立即关闭。")
            .define("elytraRollEnabled", true);

    public static final ModConfigSpec.BooleanValue CHEST_SENSE_ENABLED = CLIENT_BUILDER
            .comment("允许按感知键（默认PgUp，可改绑）显示10秒金色透墙线框，标记附近已加载的存储方块，包含支持标准物品存储接口的模组方块。")
            .define("chestSenseEnabled", true);

    public static final ModConfigSpec.IntValue CHEST_SENSE_RADIUS = CLIENT_BUILDER
            .comment("宝箱感知的球形范围，单位为格；仅扫描已加载的区块。")
            .defineInRange("chestSenseRadius", 32, 8, 128);

    public static final ModConfigSpec.BooleanValue FPS_HUD_ENABLED = CLIENT_BUILDER
            .comment("简化版 F3 HUD：按 F3 切换帧率（动态颜色）与 CPU/GPU/内存占用率的显示。默认开启。")
            .define("fpsHudEnabled", true);

    public static final int FPS_HUD_POSITION_SCALE = 10_000;
    public static final ModConfigSpec.IntValue FPS_HUD_X = CLIENT_BUILDER
            .defineInRange("fpsHudX", 0, 0, FPS_HUD_POSITION_SCALE);
    public static final ModConfigSpec.IntValue FPS_HUD_Y = CLIENT_BUILDER
            .defineInRange("fpsHudY", FPS_HUD_POSITION_SCALE, 0, FPS_HUD_POSITION_SCALE);

    public static void saveFpsHudPosition(int x, int y) {
        FPS_HUD_X.set(x);
        FPS_HUD_Y.set(y);
        CLIENT_SPEC.save();
    }

    static final ModConfigSpec SPEC = BUILDER.build();
    public static final ModConfigSpec.BooleanValue LUNAR_SHADER_MOON_COMPATIBILITY = CLIENT_BUILDER
            .comment("Tint the moon texture and scale super moons with Iris shader packs. No fullscreen grading or night-vision changes.",
                    "Only shader packs that use Minecraft's moon texture/geometry can show these changes. Disable to leave shader-pack moons untouched.")
            .define("lunarShaderMoonCompatibility", true);
    static final ModConfigSpec SERVER_SPEC = SERVER_BUILDER.build();
    static final ModConfigSpec CLIENT_SPEC = CLIENT_BUILDER.build();

    private static boolean validateItemName(final Object obj) {
        return obj instanceof String itemName && BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(itemName));
    }
}
