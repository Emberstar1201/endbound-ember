package com.emberstar.endbounember.world.meteor;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.MeteorPayload;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class MeteorEvents {
    private MeteorEvents() {}
    public static boolean isNight(long time) {
        long tick = Math.floorMod(time, 24000L);
        return tick >= 13000 && tick < 23000;
    }
    public static boolean shower(ServerLevel level) {
        return level.dimension() == Level.OVERWORLD && MeteorConfig.ENABLED.get() && isNight(level.getDayTime())
                && MeteorSavedData.get(level).showerDay == Math.floorDiv(level.getDayTime(), 24000L);
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (!MeteorConfig.ENABLED.get()) return;
        var level = event.getServer().overworld();
        if (!isNight(level.getDayTime())) return;
        var data = MeteorSavedData.get(level);
        long day = Math.floorDiv(level.getDayTime(), 24000L);
        if (day > data.rolledDay && data.roll(day, MeteorConfig.SHOWER_CHANCE.get(),
                MeteorConfig.COOLDOWN_DAYS.get(), level.random.nextDouble())) {
            for (var player : level.players()) player.sendSystemMessage(Component.translatable("meteor.endbound_ember.started"));
        }
        boolean shower = shower(level);
        int interval = shower ? MeteorConfig.SHOWER_INTERVAL.get() : MeteorConfig.SPORADIC_INTERVAL.get();
        if (level.isRaining() || !MeteorRhythm.due(level.getGameTime(), interval, level.getSeed())) return;
        var centers = new java.util.ArrayList<Vec3>();
        for (var player : level.players()) {
            if (!level.canSeeSky(player.blockPosition()) || centers.stream().anyMatch(p -> p.distanceToSqr(player.position()) < 192 * 192)) continue;
            centers.add(player.position());
            if (shower) emitWave(level, player, false);
            else if (level.random.nextDouble() < MeteorConfig.SPORADIC_CHANCE.get()) emit(level, player, false);
        }
    }
    public static void emit(ServerLevel level, ServerPlayer observer, boolean inView) {
        emit(level, observer, inView, 0, level.random.nextLong(), 0);
    }
    public static void emitWave(ServerLevel level, ServerPlayer observer, boolean inView) {
        int count = inView ? MeteorConfig.MAX_WAVE_SIZE.get() : MeteorRhythm.waveSize(level.random, MeteorConfig.MAX_WAVE_SIZE.get());
        int delay = 0;
        for (int i = 0; i < count; i++) {
            emit(level, observer, inView, delay, level.random.nextLong(), i);
            delay += 8 + level.random.nextInt(13);
        }
    }
    /** Also used by the disposable visual test to exercise every seeded appearance. */
    public static void emit(ServerLevel level, ServerPlayer observer, boolean inView, int delay, long seed, int index) {
        var random = net.minecraft.util.RandomSource.create(seed);
        double yaw = Math.toRadians(observer.getYRot());
        double heading = MeteorRhythm.showerHeading(level.getSeed(), Math.floorDiv(level.getDayTime(), 24000L));
        // 方位覆盖远处天空，而非只在玩家上方的小圆柱中生成；前方测试波也保留宽幅分布。
        double azimuth = inView ? yaw + (random.nextDouble() - 0.5) * 1.8
                : random.nextDouble() * Math.PI * 2;
        Vec3 direction = new Vec3(-Math.sin(azimuth), 0, Math.cos(azimuth));
        double radius = 48 + random.nextDouble() * 40;
        Vec3 origin = observer.position().add(direction.x * radius, 24 + random.nextDouble() * 24, direction.z * radius);
        // 同一夜共享平行下落方向，仅随机出现位置、时序及外观，取消交叉乱飞和随机倾角。
        // 测试命令让轨迹横穿当前视野，便于不转身就能观察整波效果。
        double angle = inView ? yaw - Math.PI / 2 : heading;
        Vec3 velocity = new Vec3(-Math.sin(angle), -0.28, Math.cos(angle)).normalize().scale(0.55);
        var packet = new MeteorPayload(origin.x, origin.y, origin.z, velocity.x, velocity.y, velocity.z, seed, level.getGameTime() + delay);
        for (var player : level.players()) {
            if (player.distanceToSqr(observer) <= 256 * 256) PacketDistributor.sendToPlayer(player, packet);
        }
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("embermeteor").requires(s -> s.hasPermission(2))
                .then(Commands.literal("status").executes(c -> {
                    var level = c.getSource().getServer().overworld();
                    c.getSource().sendSuccess(() -> Component.translatable("meteor.endbound_ember.status",
                            Component.translatable("meteor.endbound_ember." + (!MeteorConfig.ENABLED.get() ? "disabled" : shower(level) ? "shower" : "sporadic"))), false);
                    return 1;
                }))
                .then(Commands.literal("spawn").executes(c -> {
                    var player = c.getSource().getPlayerOrException();
                    if (player.level().dimension() != Level.OVERWORLD || !MeteorConfig.ENABLED.get()) {
                        c.getSource().sendFailure(Component.translatable("meteor.endbound_ember.unavailable")); return 0;
                    }
                    if (!isNight(player.level().getDayTime()) || player.level().isRaining()) {
                        c.getSource().sendFailure(Component.translatable("meteor.endbound_ember.need_clear_night")); return 0;
                    }
                    emit(player.serverLevel(), player, true);
                    c.getSource().sendSuccess(() -> Component.translatable("meteor.endbound_ember.spawned"), false);
                    return 1;
                }))
                .then(Commands.literal("burst").executes(c -> {
                    var player = c.getSource().getPlayerOrException();
                    if (player.level().dimension() != Level.OVERWORLD || !MeteorConfig.ENABLED.get()) {
                        c.getSource().sendFailure(Component.translatable("meteor.endbound_ember.unavailable")); return 0;
                    }
                    if (!isNight(player.level().getDayTime()) || player.level().isRaining()) {
                        c.getSource().sendFailure(Component.translatable("meteor.endbound_ember.need_clear_night")); return 0;
                    }
                    emitWave(player.serverLevel(), player, true);
                    c.getSource().sendSuccess(() -> Component.translatable("meteor.endbound_ember.burst"), false);
                    return 1;
                }))
                .then(Commands.literal("start").executes(c -> {
                    if (!MeteorConfig.ENABLED.get()) { c.getSource().sendFailure(Component.translatable("meteor.endbound_ember.unavailable")); return 0; }
                    var level = c.getSource().getServer().overworld();
                    if (!isNight(level.getDayTime())) level.setDayTime(Math.floorDiv(level.getDayTime(), 24000L) * 24000 + 14000);
                    MeteorSavedData.get(level).select(Math.floorDiv(level.getDayTime(), 24000L), true);
                    c.getSource().sendSuccess(() -> Component.translatable("meteor.endbound_ember.started"), true);
                    return 1;
                }))
                .then(Commands.literal("end").executes(c -> {
                    var level = c.getSource().getServer().overworld();
                    MeteorSavedData.get(level).select(Math.floorDiv(level.getDayTime(), 24000L), false);
                    c.getSource().sendSuccess(() -> Component.translatable("meteor.endbound_ember.ended"), true);
                    return 1;
                })));
    }
}
