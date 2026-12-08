package com.emberstar.endbounember.entity;

import java.util.Objects;

import javax.annotation.Nullable;

import com.emberstar.endbounember.EndboundEmber;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 劝勉·十四行诗：圣女决斗前由挑战者选择的最多 4 条正面效果。
 * <p>所有计时与状态都挂在圣女实体上；挑战者同时只有一人，因此不需要按玩家分表。</p>
 */
public final class AnahitaSonnetState {
    public static final int MAX_LINES = 14;
    public static final int MAX_SELECTED = 4;
    public static final int ALL_MASK = (1 << MAX_LINES) - 1;

    private static final ResourceLocation SPEED_ID = EndboundEmber.id("sonnet/speed");
    private static final ResourceLocation CADENCE_ID = EndboundEmber.id("sonnet/cadence");
    private static final ResourceLocation JUMP_ID = EndboundEmber.id("sonnet/jump");
    private static final ResourceLocation ANSWER_ID = EndboundEmber.id("sonnet/answer");
    private static final ResourceLocation AMBUSH_ID = EndboundEmber.id("sonnet/ambush");
    private static final ResourceLocation WARNING_ID = EndboundEmber.id("sonnet/warning");

    private int mask;
    private boolean maxHealthReduced;
    private boolean sparkMarked;
    private int sparkLevel = 1;

    private int answerTicks;
    private int ambushTicks;
    private int ambushDefenseTicks;
    private int layerRecharge;
    private int layers;
    private int retortCooldown;
    private int interruptCooldown;
    private int typeTicks;
    private int lifestealTicks = 20;
    private float lifestealBudget = 4.0F;
    private boolean warningActive;
    @Nullable
    private Holder<DamageType> lastType;

    public int mask() {
        return this.mask;
    }

    /** 开战前写入选择；同时把本轮所有计时重置为初始值。 */
    public void setMask(int mask) {
        this.mask = mask & ALL_MASK;
        this.answerTicks = 0;
        this.ambushTicks = 0;
        this.ambushDefenseTicks = 0;
        this.layers = 0;
        this.layerRecharge = has(4) ? 200 : 0;
        this.retortCooldown = 0;
        this.interruptCooldown = 0;
        this.typeTicks = 0;
        this.lastType = null;
        this.lifestealTicks = 20;
        this.lifestealBudget = 4.0F;
        this.warningActive = false;
        this.sparkMarked = false;
        this.sparkLevel = 1;
    }

    public boolean has(int line) {
        return line >= 1 && line <= MAX_LINES && (this.mask & (1 << (line - 1))) != 0;
    }

    public boolean hasAny() {
        return this.mask != 0;
    }

    public boolean isMaxHealthReduced() {
        return this.maxHealthReduced;
    }

    public void markMaxHealthReduced() {
        this.maxHealthReduced = true;
    }

    public boolean isSparkMarked() {
        return this.sparkMarked;
    }

    public int sparkLevel() {
        return this.sparkLevel;
    }

    public void markSpark(int level) {
        this.sparkMarked = true;
        this.sparkLevel = Math.max(1, Math.min(3, level));
    }

    /** 受到投射物命中后由 III 行触发，2 秒移速加成。 */
    public void triggerAnswer() {
        if (has(3)) this.answerTicks = 40;
    }

    /** 圣女借 IX 行传送突袭后，给挑战者 4 秒反应时间。 */
    public void triggerAmbush() {
        if (has(9)) {
            this.ambushTicks = 80;
            this.ambushDefenseTicks = 80;
        }
    }

    /** 消耗 IV 行的一层「诗行」，成功时该次投射物伤害减免 60%。 */
    public boolean consumeLayer() {
        if (this.layers <= 0) return false;
        this.layers--;
        // 消耗后重新开始 10 秒充能，避免连续受击时额外加速叠层。
        this.layerRecharge = 200;
        return true;
    }

    /** V 行：被戒律 V 完全免疫时，每 6 秒允许一次 15% 反击。 */
    public boolean tryRetort() {
        if (!has(5) || this.retortCooldown > 0) return false;
        this.retortCooldown = 120;
        return true;
    }

    /** VI 行：每 20 秒允许一次不被戒律 VI 打断物品使用。 */
    public boolean tryPreventInterrupt() {
        if (!has(6) || this.interruptCooldown > 0) return false;
        this.interruptCooldown = 400;
        return true;
    }

    /**
     * VIII 行：记录本次伤害类型；若上一次记录仍有效且类型不同，则返回 true（本次 +10%）。
     */
    public boolean acceptType(Holder<DamageType> type) {
        boolean varied = this.lastType != null && this.typeTicks > 0
                && !Objects.equals(this.lastType, type);
        this.lastType = type;
        this.typeTicks = 120;
        return varied;
    }

    public int ambushDefenseTicks() {
        return this.ambushDefenseTicks;
    }

    /** 按每秒 4 点的额度提取 XIII 行的治疗量。 */
    public float spendLifesteal(float desired) {
        float amount = Math.min(Math.max(0.0F, desired), this.lifestealBudget);
        this.lifestealBudget -= amount;
        return amount;
    }

    /** 每个战斗 tick 推进计时并刷新属性。 */
    public void tick(ServerPlayer player, boolean warning) {
        if (this.answerTicks > 0) this.answerTicks--;
        if (this.ambushTicks > 0) this.ambushTicks--;
        if (this.ambushDefenseTicks > 0) this.ambushDefenseTicks--;
        if (this.retortCooldown > 0) this.retortCooldown--;
        if (this.interruptCooldown > 0) this.interruptCooldown--;
        if (this.typeTicks > 0 && --this.typeTicks == 0) this.lastType = null;
        if (this.layers < 2 && --this.layerRecharge <= 0) {
            this.layers++;
            this.layerRecharge = 200;
        }
        if (--this.lifestealTicks <= 0) {
            this.lifestealTicks = 20;
            this.lifestealBudget = 4.0F;
        }
        this.warningActive = warning;
        this.updateModifiers(player);
    }

    private void updateModifiers(ServerPlayer player) {
        apply(player, Attributes.MOVEMENT_SPEED, SPEED_ID, has(1) ? 0.12D : 0.0D);
        apply(player, Attributes.ATTACK_SPEED, CADENCE_ID, has(2) ? 0.10D : 0.0D);
        apply(player, Attributes.JUMP_STRENGTH, JUMP_ID, has(7) ? 0.20D : 0.0D);
        apply(player, Attributes.MOVEMENT_SPEED, ANSWER_ID, this.answerTicks > 0 ? 0.10D : 0.0D);
        apply(player, Attributes.MOVEMENT_SPEED, AMBUSH_ID, this.ambushTicks > 0 ? 0.20D : 0.0D);
        apply(player, Attributes.MOVEMENT_SPEED, WARNING_ID,
                this.warningActive && has(12) ? 0.15D : 0.0D);
    }

    private static void apply(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id,
            double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        if (amount <= 0.0D) {
            instance.removeModifier(id);
            return;
        }
        if (!instance.hasModifier(id)) {
            instance.addTransientModifier(new AttributeModifier(id, amount,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    /** 战斗结束后移除全部属性并清空选择。 */
    public void reset(@Nullable ServerPlayer player) {
        this.mask = 0;
        this.maxHealthReduced = false;
        this.sparkMarked = false;
        this.answerTicks = 0;
        this.ambushTicks = 0;
        this.ambushDefenseTicks = 0;
        this.layers = 0;
        this.layerRecharge = 0;
        this.retortCooldown = 0;
        this.interruptCooldown = 0;
        this.typeTicks = 0;
        this.lastType = null;
        this.lifestealTicks = 20;
        this.lifestealBudget = 4.0F;
        this.warningActive = false;
        if (player != null) {
            remove(player, Attributes.MOVEMENT_SPEED, SPEED_ID);
            remove(player, Attributes.MOVEMENT_SPEED, ANSWER_ID);
            remove(player, Attributes.MOVEMENT_SPEED, AMBUSH_ID);
            remove(player, Attributes.MOVEMENT_SPEED, WARNING_ID);
            remove(player, Attributes.ATTACK_SPEED, CADENCE_ID);
            remove(player, Attributes.JUMP_STRENGTH, JUMP_ID);
        }
    }

    private static void remove(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) instance.removeModifier(id);
    }
}
