package com.emberstar.endbounember.world.lunar;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.LunarStatePayload;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CropBlock;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class LunarEvents {
    private static final net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData SUPER_SLIMES =
            new net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData(net.minecraft.world.entity.EntityType.SLIME, 30, 1, 3);
    public static final TagKey<Item> CROPS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "lunar_harvest_crops"));
    private LunarEvents() {}
    public static boolean isNight(long time) { return Math.floorMod(time, 24000L) >= 12000L; }
    public static LunarEventType current(Level level) {
        if (!(level instanceof ServerLevel server) || level.dimension() != Level.OVERWORLD || !LunarConfig.ENABLED.get())
            return LunarEventType.NONE;
        var data = LunarSavedData.get(server);
        return isNight(level.getDayTime()) && data.eventDay == Math.floorDiv(level.getDayTime(), 24000L)
                ? data.selected : LunarEventType.NONE;
    }
    public static int discountedCost(int original) {
        return discountedCost(original, LunarEventType.BLUE);
    }
    public static int discountedCost(int original, LunarEventType type) {
        return original <= 0 ? original : Math.max(1, (int) Math.ceil(original * type.costMultiplier()));
    }
    /** Single mutually exclusive draw; disabled/cooldown events leave ordinary nights available. */
    public static LunarEventType choose(long day, int phase, long lastSpecial, long lastSuper, double roll) {
        if (day - lastSpecial < LunarConfig.NORMAL_GAP.get()) return LunarEventType.NONE;
        boolean superEligible = phase == 0 && day - lastSuper >= LunarConfig.SUPER_GAP.get();
        double[] weights = {LunarConfig.BLOOD_CHANCE.get(), LunarConfig.HARVEST_CHANCE.get(),
                LunarConfig.BLUE_CHANCE.get(), superEligible ? LunarConfig.SUPER_CHANCE.get() : 0,
                superEligible ? LunarConfig.SUPER_BLOOD_CHANCE.get() : 0,
                superEligible ? LunarConfig.SUPER_HARVEST_CHANCE.get() : 0,
                superEligible ? LunarConfig.SUPER_BLUE_CHANCE.get() : 0};
        double total = java.util.Arrays.stream(weights).sum();
        double cursor = roll * Math.max(1, total);
        for (int i = 0; i < weights.length; i++) {
            cursor -= weights[i];
            if (cursor < 0) return LunarEventType.values()[i + 1];
        }
        return LunarEventType.NONE;
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 != 0) return;
        ServerLevel level = event.getServer().overworld();
        var data = LunarSavedData.get(level);
        long day = Math.floorDiv(level.getDayTime(), 24000L);
        if (LunarConfig.ENABLED.get() && isNight(level.getDayTime()) && day > data.rolledDay) {
            data.select(day, choose(day, level.getMoonPhase(), data.lastSpecialDay, data.lastSuperDay, level.random.nextDouble()));
        }
        LunarEventType active = current(level);
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            LunarEventType visible = player.level().dimension() == Level.OVERWORLD ? active : LunarEventType.NONE;
            var persistent = player.getPersistentData();
            String stamp = day + ":" + visible.id;
            if (!stamp.equals(persistent.getString("EndboundLunarNotice"))) {
                String previous = persistent.getString("EndboundLunarNotice");
                persistent.putString("EndboundLunarNotice", stamp);
                sync(player);
                if (visible != LunarEventType.NONE) announce(player, visible);
                else if (!previous.isEmpty() && !previous.endsWith(":none"))
                    player.sendSystemMessage(Component.translatable("lunar.endbound_ember.ended"));
                if (player.containerMenu instanceof AnvilMenu anvil) anvil.createResult();
            }
            if (visible.isBlood() && LunarConfig.BLOOD_BLOCKS_SLEEP.get() && player.isSleeping()) player.stopSleepInBed(true, true);
            if (visible.isBlue() && !player.isSpectator())
                player.addEffect(new MobEffectInstance(MobEffects.LUCK, 45, visible == LunarEventType.SUPER_BLUE ? 4 : 0, true, false, false));
        }
    }
    private static void announce(ServerPlayer player, LunarEventType type) {
        player.sendSystemMessage(Component.translatable("lunar.endbound_ember.started", type.title()));
        player.sendSystemMessage(Component.translatable("lunar.endbound_ember." + type.id + ".help"));
        player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.AMBIENT, 0.7F, type.isBlood() ? 0.6F : 1.0F);
    }
    public static void sync(ServerPlayer player) {
        var data = LunarSavedData.get(player.serverLevel().getServer().overworld());
        PacketDistributor.sendToPlayer(player, new LunarStatePayload(current(player.level()).id, data.eventDay));
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) { joined(event); }
    @SubscribeEvent public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) { joined(event); }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) { joined(event); }
    private static void joined(PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            player.getPersistentData().remove("EndboundLunarNotice");
            sync(player);
        }
    }
    @SubscribeEvent public static void sleep(CanPlayerSleepEvent event) {
        if (current(event.getLevel()).isBlood() && LunarConfig.BLOOD_BLOCKS_SLEEP.get()) {
            event.setProblem(Player.BedSleepingProblem.OTHER_PROBLEM);
            event.getEntity().displayClientMessage(Component.translatable("lunar.endbound_ember.no_sleep"), true);
        }
    }
    @SubscribeEvent public static void experience(PlayerXpEvent.XpChange event) {
        var type = current(event.getEntity().level());
        if (event.getAmount() > 0 && type.isBlue())
            event.setAmount((int) Math.min(Integer.MAX_VALUE, Math.floor(event.getAmount() * type.experienceMultiplier())));
    }
    @SubscribeEvent public static void potentialSpawns(LevelEvent.PotentialSpawns event) {
        if (!(event.getLevel() instanceof ServerLevel level) || current(level) != LunarEventType.SUPER
                || event.getMobCategory() != net.minecraft.world.entity.MobCategory.MONSTER
                || event.getPos().getY() < level.getSeaLevel() - 13 || !level.canSeeSky(event.getPos())) return;
        if (event.getSpawnerDataList().stream().noneMatch(entry -> entry.type == net.minecraft.world.entity.EntityType.SLIME))
            event.addSpawnerData(SUPER_SLIMES);
    }
    @SubscribeEvent public static void harvest(BlockDropsEvent event) {
        if (!current(event.getLevel()).isHarvest() || !(event.getState().getBlock() instanceof CropBlock crop)
                || !crop.isMaxAge(event.getState())) return;
        var extras = new java.util.ArrayList<ItemEntity>();
        for (ItemEntity drop : event.getDrops()) {
            if (!drop.getItem().is(CROPS)) continue;
            double bonus = drop.getItem().getCount() * (current(event.getLevel()).harvestMultiplier() - 1);
            int amount = (int) bonus + (event.getLevel().random.nextDouble() < bonus % 1 ? 1 : 0);
            while (amount > 0) {
                int count = Math.min(amount, drop.getItem().getMaxStackSize());
                extras.add(new ItemEntity(event.getLevel(), drop.getX(), drop.getY(), drop.getZ(), drop.getItem().copyWithCount(count)));
                amount -= count;
            }
        }
        event.getDrops().addAll(extras);
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("embermoon").requires(source -> source.hasPermission(2))
                .then(Commands.literal("status").executes(context -> {
                    context.getSource().sendSuccess(() -> Component.translatable("lunar.endbound_ember.status",
                            current(context.getSource().getLevel()).title()), false); return 1;
                }))
                .then(Commands.literal("end").executes(context -> {
                    var level = context.getSource().getServer().overworld();
                    LunarSavedData.get(level).select(Math.floorDiv(level.getDayTime(), 24000L), LunarEventType.NONE);
                    for (var player : level.getServer().getPlayerList().getPlayers()) sync(player);
                    context.getSource().sendSuccess(() -> Component.translatable("lunar.endbound_ember.ended"), true); return 1;
                }))
                .then(Commands.literal("start").then(Commands.argument("event", StringArgumentType.word())
                        .suggests((context, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                new String[]{"blood", "harvest", "blue", "super", "super_blood", "super_harvest", "super_blue"}, builder))
                        .executes(context -> {
                            var type = LunarEventType.fromId(StringArgumentType.getString(context, "event"));
                            if (type == LunarEventType.NONE || !LunarConfig.ENABLED.get()) {
                                context.getSource().sendFailure(Component.translatable("lunar.endbound_ember.invalid")); return 0;
                            }
                            var level = context.getSource().getServer().overworld();
                            long day = Math.floorDiv(level.getDayTime(), 24000L);
                            if (!isNight(level.getDayTime())) level.setDayTime(day * 24000L + 13000L);
                            LunarSavedData.get(level).select(day, type);
                            for (var player : level.getServer().getPlayerList().getPlayers()) sync(player);
                            context.getSource().sendSuccess(() -> Component.translatable("lunar.endbound_ember.started", type.title()), true);
                            return 1;
                        }))));
    }
}
