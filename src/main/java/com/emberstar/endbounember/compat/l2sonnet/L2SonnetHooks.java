package com.emberstar.endbounember.compat.l2sonnet;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.IlluminationSonnetRules;
import com.emberstar.endbounember.entity.ZombieGirl;
import com.emberstar.endbounember.network.CompanionTraitDisplayPayload;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 仅在精确版本门控通过后解析上游符号，编译及无联动加载均不需要 L2。 */
@EventBusSubscriber(modid = "endbound_ember")
public final class L2SonnetHooks {
    private static final String HEALTH_LEVEL = "endbound_ember:sonnet_health_level";
    private static final String TANK = "endbound_ember:sonnet_tank";
    private static final String SPEEDY = "endbound_ember:sonnet_speedy";
    private static final ResourceLocation TANK_ID = id("tank");
    private static final ResourceLocation SPEEDY_ID = id("speedy");
    private static final ResourceLocation MASTER_ID = id("master");
    private static final ResourceLocation HEALTH_MODIFIER = id("hostility_health");
    private static final ResourceLocation SPLIT_ID = id("split");
    private static final String DERIVED = "endbound_ember:companion_trait_derivations";
    private static final String EQUIPMENT_CAP = "endbound_ember:companion_equipment_cap";
    // 只在逻辑服务端访问。值不持有实体，卸载后可随实体回收。
    private static final Map<ZombieGirl, EquipmentState> EQUIPMENT = new WeakHashMap<>();
    private static final ThreadLocal<EquipmentInit> INITIALIZING = new ThreadLocal<>();

    private static final class EquipmentState {
        long revision = -1;
        Map<Object, Integer> symbols = Map.of();
        Map<Object, Integer> active = Map.of();
        final Map<Object, ArrayList<EquipmentModifier>> modifiers = new LinkedHashMap<>();
        boolean refreshing;
    }

    private record EquipmentModifier(Holder<Attribute> attribute, ResourceLocation id) {}
    private record EquipmentInit(ZombieGirl girl, Object cap, Object source, CompoundTag derived,
                                 ArrayList<EquipmentModifier> modifiers) {}

    private L2SonnetHooks() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("l2hostility", path);
    }

    private static IlluminationSonnetRules rules(LivingEntity entity) {
        if (entity != null && entity.level() instanceof ServerLevel level && level.getServer().overworld() != null) {
            return IlluminationSonnetRules.get(level.getServer());
        }
        return null;
    }

    public static int effectiveLevel(LivingEntity entity, int level) {
        var rules = rules(entity);
        return rules == null || rules.cap() < 0 ? level : Math.min(level, rules.cap());
    }

    public static int markScaledLevel(LivingEntity entity, int level) {
        int effective = effectiveLevel(entity, level);
        if (entity.level() instanceof ServerLevel && entity.getAttribute(Attributes.MAX_HEALTH) != null) {
            if (effective < level) entity.getPersistentData().putInt(HEALTH_LEVEL, effective);
            else entity.getPersistentData().remove(HEALTH_LEVEL);
        }
        return effective;
    }

    public static boolean suppressed(LivingEntity entity, Object trait) {
        var rules = rules(entity);
        return rules != null && !rules.suppressed().isEmpty() && trait != null
                && rules.suppressed().contains(traitId(trait));
    }

    public static void filterGeneratedTraits(LivingEntity entity, Map<?, ?> traits) {
        var rules = rules(entity);
        if (rules != null && !rules.suppressed().isEmpty()) {
            traits.keySet().removeIf(trait -> trait != null && rules.suppressed().contains(traitId(trait)));
        }
    }

    public static boolean active(LivingEntity entity, Object trait) {
        // 客户端仍使用上游的原始词条与表现；服务器判定才应用全服规则。
        return trait != null && !suppressed(entity, trait) && !banned(trait);
    }

    public static boolean masterSuppressed(LivingEntity entity) {
        var rules = rules(entity);
        return rules != null && rules.suppressed().contains(MASTER_ID);
    }

    public static LivingEntity damageTarget(Object damage) {
        return (LivingEntity) invoke(Access.DAMAGE_TARGET, damage);
    }

    public static LivingEntity sourceAttacker(Object sourceEvent) {
        return (LivingEntity) invoke(Access.SOURCE_ATTACKER, sourceEvent);
    }

    @SuppressWarnings("unchecked")
    public static Map<Object, Integer> nativeTraits(Object cap) {
        return (Map<Object, Integer>) read(Access.NATIVE_TRAITS, cap);
    }

    // 只供指定的执行点调用。上游通用查询、继承和掉落仍只读取原生 map。
    public static LinkedHashMap<Object, Integer> executionTraits(LivingEntity entity, Object cap,
            LinkedHashMap<Object, Integer> nativeTraits) {
        var equipped = equippedTraits(entity, cap, nativeTraits);
        if (equipped.isEmpty()) return nativeTraits;
        var result = new LinkedHashMap<>(nativeTraits);
        equipped.forEach(result::putIfAbsent);
        return result;
    }

    public static void dispatch(LivingEntity entity, Object cap, BiConsumer<Object, Integer> callback, Runnable original) {
        var nativeTraits = nativeTraits(cap);
        var equipped = equippedTraits(entity, cap, nativeTraits);
        original.run();
        equipped.forEach((trait, rank) -> {
            if (!nativeTraits.containsKey(trait)) callback.accept(trait, rank);
        });
    }

    public static int executionRank(LivingEntity entity, Object cap, Object trait) {
        var nativeTraits = cap == null ? Map.<Object, Integer>of() : nativeTraits(cap);
        var equipped = equippedTraits(entity, cap, nativeTraits);
        return active(entity, trait) ? nativeTraits.getOrDefault(trait, equipped.getOrDefault(trait, 0)) : 0;
    }

    public static boolean masterActive(LivingEntity entity, Object cap) {
        return executionRank(entity, cap, Access.TRAITS.get(MASTER_ID)) > 0;
    }

    public static boolean minionLinkActive(Object data, LivingEntity minion) {
        if (!(minion.level() instanceof ServerLevel level)) return true;
        if (masterSuppressed(minion)) return false;
        Object master = read(Access.MINION_MASTER, data);
        if (master == null) master = level.getEntity((java.util.UUID) read(Access.MINION_UUID, data));
        return !(master instanceof ZombieGirl girl) || masterActive(girl, existingCap(girl));
    }

    public static boolean protectLinkedMaster(LivingEntity master) {
        return !(master instanceof ZombieGirl girl) || masterActive(girl, existingCap(girl));
    }

    public static boolean companionMaster(LivingEntity entity) {
        return entity instanceof ZombieGirl && entity.level() instanceof ServerLevel;
    }

    public static boolean protectMaster(LivingEntity entity, Object cap) {
        return !companionMaster(entity) || masterActive(entity, cap);
    }

    public static boolean skipRandomInit(LivingEntity entity) {
        return companionMaster(entity) && !isProper(entity);
    }

    private static boolean isProper(LivingEntity entity) {
        return (boolean) invoke(Access.IS_PROPER, Access.MOB_TYPE, entity);
    }

    private static final ThreadLocal<LivingEntity> SPLIT_CHILD = new ThreadLocal<>();

    public static boolean applySplitDecay(LivingEntity child) {
        return SPLIT_CHILD.get() == child;
    }

    public static void copyForSplit(LivingEntity parent, LivingEntity child, Runnable original) {
        if (!(parent instanceof ZombieGirl) || !needsEquippedSplitDecay(parent)) {
            original.run();
            return;
        }
        var previous = SPLIT_CHILD.get();
        SPLIT_CHILD.set(child);
        try {
            if (isProper(parent) && isProper(child)) original.run();
            else {
                Object cap = invoke(Access.GET_OR_CREATE, Access.MOB_TYPE, child);
                invoke(Access.COPY_FROM, cap, parent, child, existingCap(parent));
            }
        } finally {
            if (previous == null) SPLIT_CHILD.remove();
            else SPLIT_CHILD.set(previous);
        }
    }

    private static boolean needsEquippedSplitDecay(LivingEntity parent) {
        Object cap = existingCap(parent);
        if (cap == null) return false;
        Object split = Access.TRAITS.get(SPLIT_ID);
        var nativeTraits = nativeTraits(cap);
        return !nativeTraits.containsKey(split) && equippedTraits(parent, cap, nativeTraits).containsKey(split);
    }

    private static Map<Object, Integer> scanSymbols(ZombieGirl girl, EquipmentState state) {
        long revision = girl.getCompanionInventoryRevision();
        if (state.revision != revision) {
            var symbols = new LinkedHashMap<Object, Integer>();
            for (int slot = 0; slot < girl.getCompanionInventorySize(); slot++) {
                var stack = girl.getCompanionStack(slot);
                if (!stack.isEmpty() && Access.SYMBOL.isInstance(stack.getItem())) {
                    Object trait = invoke(Access.SYMBOL_GET, stack.getItem());
                    if (trait != null) symbols.put(trait, 1);
                }
            }
            state.symbols = symbols;
            state.revision = revision;
        }
        return state.symbols;
    }

    private static Map<Object, Integer> equippedTraits(LivingEntity entity, Object cap, Map<Object, Integer> nativeTraits) {
        if (!(entity instanceof ZombieGirl girl) || !(girl.level() instanceof ServerLevel)) return Map.of();
        var state = EQUIPMENT.computeIfAbsent(girl, ignored -> new EquipmentState());
        if (state.refreshing) return state.active;
        state.refreshing = true;
        try {
            var symbols = girl.isTamed() ? scanSymbols(girl, state) : Map.<Object, Integer>of();
            if (symbols.isEmpty() && state.active.isEmpty()) return state.active;
            var storage = girl.getPersistentData().getCompound(DERIVED);
            var next = new LinkedHashMap<Object, Integer>();
            for (var trait : symbols.keySet()) {
                if (!active(girl, trait) || nativeTraits.containsKey(trait)) continue;
                next.put(trait, 1);
                String key = traitId(trait).toString();
                if (!storage.contains(key, Tag.TAG_COMPOUND)) {
                    var derived = new CompoundTag();
                    // 先记录一次初始化，包括未抽到派生的情况；卸下、压制和重新加载都不重骰。
                    postInitEquipment(girl, cap, trait, derived);
                    storage.put(key, derived);
                    girl.getPersistentData().put(DERIVED, storage);
                }
                var derived = storage.getCompound(key);
                for (String name : derived.getAllKeys()) {
                    ResourceLocation id = ResourceLocation.tryParse(name);
                    Object child = id == null ? null : Access.TRAITS.get(id);
                    int rank = derived.getInt(name);
                    if (rank > 0 && active(girl, child) && !nativeTraits.containsKey(child)) {
                        next.merge(child, rank, Math::max);
                    }
                }
            }
            if (!state.active.equals(next)) {
                for (var trait : state.active.keySet()) {
                    if (!next.containsKey(trait) || !state.active.get(trait).equals(next.get(trait))) {
                        var modifiers = state.modifiers.remove(trait);
                        if (modifiers != null) for (var modifier : modifiers) {
                            removeModifier(girl.getAttribute(modifier.attribute()), modifier.id());
                        }
                    }
                }
                for (var entry : next.entrySet()) {
                    var trait = entry.getKey();
                    if (!entry.getValue().equals(state.active.get(trait))) {
                        var modifiers = new ArrayList<EquipmentModifier>();
                        var previous = INITIALIZING.get();
                        INITIALIZING.set(new EquipmentInit(girl, cap, trait, null, modifiers));
                        try {
                            invoke(Access.INITIALIZE, trait, girl, entry.getValue());
                        } finally {
                            restoreInit(previous);
                        }
                        if (!modifiers.isEmpty()) state.modifiers.put(trait, modifiers);
                    }
                }
                state.active = next;
                sendTraitDisplay(girl, next, null);
                if (girl.isAlive() && girl.getHealth() > girl.getMaxHealth()) girl.setHealth(girl.getMaxHealth());
            }
            return state.active;
        } finally {
            state.refreshing = false;
        }
    }

    private static void postInitEquipment(ZombieGirl girl, Object cap, Object trait, CompoundTag derived) {
        var previous = INITIALIZING.get();
        INITIALIZING.set(new EquipmentInit(girl, cap, trait, derived, null));
        try {
            invoke(Access.POST_INIT, trait, girl, 1);
        } finally {
            restoreInit(previous);
        }
    }

    private static void restoreInit(EquipmentInit previous) {
        if (previous == null) INITIALIZING.remove();
        else INITIALIZING.set(previous);
    }

    public static boolean captureDerived(Object cap, Object trait, int rank) {
        var init = INITIALIZING.get();
        if (init == null || init.cap() != cap || init.derived() == null) return false;
        if (trait != null && rank > 0) init.derived().putInt(traitId(trait).toString(), rank);
        return true;
    }

    public static boolean applyEquipmentAttribute(LivingEntity entity, Holder<Attribute> attribute, String name,
            double amount, AttributeModifier.Operation operation) {
        var init = INITIALIZING.get();
        if (init == null || init.girl() != entity || init.modifiers() == null) return false;
        var instance = entity.getAttribute(attribute);
        if (instance != null) {
            var source = traitId(init.source());
            var modifierId = ResourceLocation.fromNamespaceAndPath("endbound_ember",
                    "companion_trait/" + source.getNamespace() + "/" + source.getPath() + "/" + name);
            instance.removeModifier(modifierId);
            instance.addTransientModifier(new AttributeModifier(modifierId, amount, operation));
            init.modifiers().add(new EquipmentModifier(attribute, modifierId));
        }
        return true;
    }

    public static void tickEquipment(LivingEntity mob, Object cap) {
        if (!(mob instanceof ZombieGirl) || mob.isRemoved()) return;
        equippedTraits(mob, cap, nativeTraits(cap)).forEach((trait, rank) -> invoke(Access.TICK, trait, mob, rank));
    }

    public static Registry<?> traits() {
        return Access.TRAITS;
    }

    /**
     * 测试用：给指定活体实体强制注入一条 L2Hostility 词条。
     * 直接写入 cap.traits 并调用 initialize/postInit，不走随机生成流程。
     *
     * @return 成功注入返回 true；L2Hostility 未加载、词条不存在或实体无 cap 时返回 false。
     */
    public static boolean forceTrait(LivingEntity entity, ResourceLocation traitId, int rank) {
        if (!L2SonnetSupport.enabled() || entity == null || traitId == null || rank <= 0) return false;
        Object trait = Access.TRAITS.get(traitId);
        if (trait == null) return false;
        try {
            Object cap = invoke(Access.GET_OR_CREATE, Access.MOB_TYPE, entity);
            if (cap == null) return false;
            // 先注入到原生 traits map，让后续的 rank 查询和 refresh 能看到它
            @SuppressWarnings("unchecked")
            Map<Object, Integer> nativeMap = (Map<Object, Integer>) Access.NATIVE_TRAITS.get(cap);
            if (nativeMap == null) return false;
            nativeMap.put(trait, rank);
            invoke(Access.INITIALIZE, trait, entity, rank);
            invoke(Access.POST_INIT, trait, entity, rank);
            return true;
        } catch (ReflectiveOperationException ex) {
            EndboundEmber.LOGGER.warn("强制注入词条失败：{}", ex.getMessage());
            return false;
        }
    }

    public static boolean suppressNativeAttributes(LivingEntity entity, Object trait) {
        if (!suppressed(entity, trait)) return false;
        ResourceLocation id = traitId(trait);
        if (!TANK_ID.equals(id) && !SPEEDY_ID.equals(id)) return false;
        removeNativeAttribute(entity, id);
        return true;
    }

    public static String descriptionId(Object trait) {
        return (String) invoke(Access.DESCRIPTION_ID, trait);
    }

    private static int rawLevel(Object cap) {
        return (Integer) invoke(Access.LEVEL, cap);
    }

    private static ResourceLocation traitId(Object trait) {
        return (ResourceLocation) invoke(Access.TRAIT_ID, trait);
    }

    private static int traitColor(Object trait) {
        return (Integer) invoke(Access.TRAIT_COLOR, trait);
    }

    private static boolean banned(Object trait) {
        return (Boolean) invoke(Access.BANNED, trait);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoinLevel(EntityJoinLevelEvent event) {
        if (IlluminationSonnetRules.supported() && event.getLevel() instanceof ServerLevel
                && event.getEntity() instanceof LivingEntity entity) refreshExisting(entity);
    }

    /** 补齐尚未进入上游首次 tick、或被附件黑名单排除的少女；不改变随机刷怪准入。 */
    @SubscribeEvent
    public static void onCompanionTick(EntityTickEvent.Pre event) {
        if (L2SonnetSupport.enabled() && event.getEntity() instanceof ZombieGirl girl
                && girl.level() instanceof ServerLevel) refreshCompanionEquipment(girl);
    }

    /** 玩家开始追踪少女时补发一次词条展示，后进入或重连的玩家也能立即看到。 */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!L2SonnetSupport.enabled() || !(event.getTarget() instanceof ZombieGirl girl)
                || !(event.getEntity() instanceof ServerPlayer player) || !girl.isTamed()
                || !(girl.level() instanceof ServerLevel)) return;
        Object cap = existingCap(girl);
        if (cap == null) return;
        sendTraitDisplay(girl, equippedTraits(girl, cap, nativeTraits(cap)), player);
    }

    private static void sendTraitDisplay(ZombieGirl girl, Map<Object, Integer> active, ServerPlayer only) {
        if (!(girl.level() instanceof ServerLevel) || girl.isRemoved()) return;
        List<CompanionTraitDisplayPayload.Line> lines = new ArrayList<>(active.size());
        for (var entry : active.entrySet()) {
            if (entry.getKey() == null) continue;
            lines.add(new CompanionTraitDisplayPayload.Line(descriptionId(entry.getKey()),
                    entry.getValue(), traitColor(entry.getKey())));
        }
        var packet = new CompanionTraitDisplayPayload(girl.getId(), girl.getUUID(), lines);
        if (only != null) PacketDistributor.sendToPlayer(only, packet);
        else PacketDistributor.sendToPlayersTrackingEntity(girl, packet);
    }

    /** 客户端只接收展示文本，不影响上游同步来的原生词条数据。 */
    public static void acceptClientDisplay(LivingEntity entity, List<CompanionTraitDisplayPayload.Line> lines) {
        if (!L2SonnetSupport.enabled()) return;
        Object cap = invoke(Access.GET_OR_CREATE, Access.MOB_TYPE, entity);
        if (!(cap instanceof CompanionTraitDisplayHolder holder)) return;
        List<Component> display = new ArrayList<>(lines.size());
        for (var line : lines) {
            MutableComponent comp = Component.translatable(line.key());
            if (line.rank() > 0) comp = comp.append(CommonComponents.SPACE)
                    .append(Component.translatable("enchantment.level." + line.rank()));
            display.add(comp.withStyle(Style.EMPTY.withColor(line.color())));
        }
        holder.companion$setDisplay(display);
    }

    public static void restoreCompanionHealth(ZombieGirl girl, CompoundTag saved) {
        if (!L2SonnetSupport.enabled() || !(girl.level() instanceof ServerLevel) || !girl.isTamed()
                || !saved.contains("Health", Tag.TAG_ANY_NUMERIC)) return;
        float health = saved.getFloat("Health");
        // 原版先读 Health 并按尚未恢复瞬态装备属性的上限钳制；背包读完后补回被钳制的部分。
        if (health > girl.getHealth() && health > 0) {
            refreshCompanionEquipment(girl);
            if (girl.getMaxHealth() > girl.getHealth()) girl.setHealth(health);
        }
    }

    public static void refreshCompanionEquipment(ZombieGirl girl) {
        if (!L2SonnetSupport.enabled() || !(girl.level() instanceof ServerLevel) || !girl.isAlive()) return;
        var state = EQUIPMENT.computeIfAbsent(girl, ignored -> new EquipmentState());
        if ((!girl.isTamed() || scanSymbols(girl, state).isEmpty()) && state.active.isEmpty()) return;
        Object cap = existingCap(girl);
        if (cap == null) {
            cap = invoke(Access.GET_OR_CREATE, Access.MOB_TYPE, girl);
            if (!isProper(girl)) girl.getPersistentData().putBoolean(EQUIPMENT_CAP, true);
        }
        equippedTraits(girl, cap, nativeTraits(cap));
    }

    // 仅在原生击杀进度和掉落判定中隐藏为装备执行创建、且尚无原生状态的附件。
    public static Optional<?> nativeRewardCap(IAttachmentHolder holder, Optional<?> original) {
        if (original.isEmpty() || !(holder instanceof ZombieGirl girl)
                || !girl.getPersistentData().getBoolean(EQUIPMENT_CAP) || isProper(girl)) return original;
        Object cap = original.get();
        return !(boolean) invoke(Access.INITIALIZED, cap) && nativeTraits(cap).isEmpty() && rawLevel(cap) == 0
                && !(boolean) invoke(Access.SUMMONED, cap) ? Optional.empty() : original;
    }

    public static void refreshLoaded(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            for (var entity : level.getAllEntities()) {
                if (entity instanceof LivingEntity living) refreshExisting(living);
            }
        }
    }

    private static Object existingCap(LivingEntity entity) {
        return ((Optional<?>) invoke(Access.EXISTING, Access.MOB_TYPE, entity)).orElse(null);
    }

    private static void refreshExisting(LivingEntity entity) {
        Object cap = existingCap(entity);
        if (cap != null) refresh(entity, cap);
        if (entity instanceof ZombieGirl girl) refreshCompanionEquipment(girl);
    }

    private static void refresh(LivingEntity entity, Object cap) {
        var rules = rules(entity);
        if (rules == null || !(Boolean) invoke(Access.INITIALIZED, cap)) return;
        CompoundTag data = entity.getPersistentData();
        var health = entity.getAttribute(Attributes.MAX_HEALTH);
        int raw = rawLevel(cap);
        int effective = rules.cap() < 0 ? raw : Math.min(raw, rules.cap());
        if (health != null && health.hasModifier(HEALTH_MODIFIER)) {
            if (effective < raw ? !data.contains(HEALTH_LEVEL, Tag.TAG_INT) || data.getInt(HEALTH_LEVEL) != effective
                    : data.contains(HEALTH_LEVEL, Tag.TAG_INT)) {
                invoke(Access.SCALE, null, cap, entity, raw);
            }
        }
        refreshNativeAttribute(entity, cap, rules, TANK_ID, TANK);
        refreshNativeAttribute(entity, cap, rules, SPEEDY_ID, SPEEDY);
        if (entity.isAlive() && entity.getHealth() > entity.getMaxHealth()) entity.setHealth(entity.getMaxHealth());
    }

    private static void refreshNativeAttribute(LivingEntity entity, Object cap, IlluminationSonnetRules rules,
            ResourceLocation id, String marker) {
        CompoundTag data = entity.getPersistentData();
        boolean blocked = rules.suppressed().contains(id);
        if (!blocked && !data.getBoolean(marker)) return;
        Object trait = Access.TRAITS.get(id);
        if (trait == null) return;
        int rank = (Integer) invoke(Access.TRAIT_LEVEL, cap, trait);
        if (blocked && rank > 0) {
            removeNativeAttribute(entity, id);
        } else if (!blocked) {
            // 标记随实体保存，离线区块内曾被撤下的修饰符也能恢复。
            if (rank > 0 && !banned(trait)) invoke(Access.INITIALIZE, trait, entity, rank);
            data.remove(marker);
        }
    }

    private static void removeNativeAttribute(LivingEntity entity, ResourceLocation trait) {
        if (TANK_ID.equals(trait)) {
            removeModifier(entity.getAttribute(Attributes.MAX_HEALTH), id("tank_health"));
            removeModifier(entity.getAttribute(Attributes.ARMOR), id("tank_armor"));
            removeModifier(entity.getAttribute(Attributes.ARMOR_TOUGHNESS), id("tank_tough"));
            entity.getPersistentData().putBoolean(TANK, true);
        } else if (SPEEDY_ID.equals(trait)) {
            removeModifier(entity.getAttribute(Attributes.MOVEMENT_SPEED), SPEEDY_ID);
            entity.getPersistentData().putBoolean(SPEEDY, true);
        }
    }

    private static void removeModifier(AttributeInstance attribute,
            ResourceLocation id) {
        if (attribute != null && attribute.hasModifier(id)) attribute.removeModifier(id);
    }

    private static Object invoke(Method method, Object target, Object... args) {
        try {
            return method.invoke(target, args);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("调用 L2Hostility 失败：" + method.getName(), ex);
        }
    }

    private static Object read(Field field, Object target) {
        try {
            return field.get(target);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("读取 L2Hostility 字段失败：" + field.getName(), ex);
        }
    }

    private static final class Access {
        private static final Object MOB_TYPE;
        private static final net.minecraft.core.Registry<?> TRAITS;
        private static final Class<?> SYMBOL;
        private static final Field NATIVE_TRAITS, MINION_UUID, MINION_MASTER, CAP_MINION;
        private static final Method EXISTING, GET_OR_CREATE, IS_PROPER, DESCRIPTION_ID, TRAIT_ID, TRAIT_COLOR, BANNED,
                INITIALIZE, INITIALIZED, POST_INIT, TICK, SCALE, LEVEL, TRAIT_LEVEL, DAMAGE_TARGET, SOURCE_ATTACKER,
                SYMBOL_GET, COPY_FROM, SUMMONED;

        static {
            try {
                Class<?> cap = Class.forName("dev.xkmc.l2hostility.content.capability.mob.MobTraitCap");
                Class<?> trait = Class.forName("dev.xkmc.l2hostility.content.traits.base.MobTrait");
                Class<?> manager = Class.forName("dev.xkmc.l2hostility.content.logic.TraitManager");
                Class<?> misc = Class.forName("dev.xkmc.l2hostility.init.registrate.LHMiscs");
                Object mob = misc.getField("MOB").get(null);
                // 附件注册对象的实现类非公开；从公开接口和基类查找方法。
                Class<?> capVal = Class.forName("dev.xkmc.l2core.init.reg.simple.AttVal$CapVal");
                MOB_TYPE = capVal.getMethod("type").invoke(mob);
                Class<?> holder = Class.forName("dev.xkmc.l2core.capability.attachment.GeneralCapabilityHolder");
                EXISTING = holder.getMethod("getExisting", IAttachmentHolder.class);
                GET_OR_CREATE = holder.getMethod("getOrCreate", IAttachmentHolder.class);
                IS_PROPER = holder.getMethod("isProper", IAttachmentHolder.class);
                SYMBOL = Class.forName("dev.xkmc.l2hostility.content.item.traits.TraitSymbol");
                SYMBOL_GET = SYMBOL.getMethod("get");
                NATIVE_TRAITS = cap.getField("traits");
                CAP_MINION = cap.getField("asMinion");
                var minion = CAP_MINION.getType();
                MINION_UUID = minion.getField("uuid");
                MINION_MASTER = minion.getField("master");
                COPY_FROM = cap.getMethod("copyFrom", LivingEntity.class, LivingEntity.class, cap);
                Class<?> traits = Class.forName("dev.xkmc.l2hostility.init.registrate.LHTraits");
                Object registry = traits.getField("TRAITS").get(null);
                TRAITS = (Registry<?>) ((Supplier<?>) registry).get();
                DESCRIPTION_ID = trait.getMethod("getDescriptionId");
                TRAIT_ID = trait.getMethod("getRegistryName");
                TRAIT_COLOR = trait.getMethod("getColor");
                BANNED = trait.getMethod("isBanned");
                INITIALIZE = trait.getMethod("initialize", LivingEntity.class, int.class);
                POST_INIT = trait.getMethod("postInit", LivingEntity.class, int.class);
                TICK = trait.getMethod("tick", LivingEntity.class, int.class);
                SOURCE_ATTACKER = Class.forName("dev.xkmc.l2damagetracker.contents.attack.CreateSourceEvent")
                        .getMethod("getAttacker");
                INITIALIZED = cap.getMethod("isInitialized");
                SUMMONED = cap.getMethod("isSummoned");
                SCALE = manager.getMethod("scale", cap, LivingEntity.class, int.class);
                LEVEL = cap.getMethod("getLevel");
                TRAIT_LEVEL = cap.getMethod("getTraitLevel", trait);
                var damage = Class.forName("dev.xkmc.l2damagetracker.contents.attack.DamageData");
                DAMAGE_TARGET = damage.getMethod("getTarget");

            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException("L2Hostility 3.0.18 的十四行诗规则接口不匹配", ex);
            }
        }
    }
}
