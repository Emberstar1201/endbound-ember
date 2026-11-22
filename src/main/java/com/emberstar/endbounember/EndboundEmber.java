package com.emberstar.endbounember;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.emberstar.endbounember.enchantment.DurabilityBoostEnchantment;
import com.emberstar.endbounember.network.FlywheelDashPayload;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// The value here should match an entry in the META-INF/neoforge.mods.toml file
@Mod(EndboundEmber.MODID)
public class EndboundEmber {
    // Define mod id in a common place for everything to reference
    public static final String MODID = "endbound_ember";
    // Directly reference a slf4j logger
    public static final Logger LOGGER = LogUtils.getLogger();
    // Create a Deferred Register to hold Items which will all be registered under the "endbound_ember" namespace
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    // Create a Deferred Register to hold CreativeModeTabs which will all be registered under the "endbound_ember" namespace
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    // 晨曦长矛：完全沿用原版 26.1.2 长矛（spear）的机制，
    // spear() 参数依次为：攻击时长(秒)、伤害倍率、突刺延迟、上马时间/阈值、击退时间/阈值、伤害判定时间/阈值
    // 这里沿用原版下界合金矛的数值，攻击时长 1.15 秒（对应攻击速度 1/1.15-4 ≈ 0.87，与原版矛一致）
    // 自带附魔在数据组件初始化时通过注册表查表添加，因此不会影响基础数值
    public static final DeferredItem<Item> DAWN_SPEAR = ITEMS.registerItem("dawn_spear", properties -> new Item(properties
            .spear(ToolMaterial.NETHERITE, 1.15F, 1.2F, 0.4F, 2.5F, 9.0F, 5.5F, 5.1F, 8.75F, 4.6F)
            // 耐久 5000（spear() 会按下界合金材质设为 2031，这里覆盖）
            .durability(5000)
            // 自带附魔：锋利 XII、亡灵杀手 XII、抢夺 XII、耐久强化 I
            .delayedComponent(DataComponents.ENCHANTMENTS, EndboundEmber::dawnSpearEnchantments)
            // 覆盖攻击属性：伤害 +15（玩家基础攻击力 1 点，合计 16 点）；
            // 攻击速度与原版矛的计算方式一致：1/1.15-4 ≈ -3.13（最终约 0.87）
            .attributes(ItemAttributeModifiers.builder()
                    .add(Attributes.ATTACK_DAMAGE,
                            new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, 15.0F, AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND)
                    .add(Attributes.ATTACK_SPEED,
                            new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, 1.0F / 1.15F - 4.0F, AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND)
                    .build())));

    /** 晨曦长矛的自带附魔表，在物品默认组件初始化时按注册表解析。 */
    private static ItemEnchantments dawnSpearEnchantments(HolderLookup.Provider registries) {
        HolderLookup.RegistryLookup<Enchantment> enchantments = registries.lookupOrThrow(Registries.ENCHANTMENT);
        ItemEnchantments.Mutable result = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        result.set(enchantments.getOrThrow(Enchantments.SHARPNESS), 12);
        result.set(enchantments.getOrThrow(Enchantments.SMITE), 12);
        result.set(enchantments.getOrThrow(Enchantments.LOOTING), 12);
        result.set(enchantments.getOrThrow(DurabilityBoostEnchantment.DURABILITY_BOOST), 1);
        return result.toImmutable();
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> ENCHANTMENTS_TAB = CREATIVE_MODE_TABS.register("enchantments", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.endbound_ember.enchantments"))
            .withTabsBefore(CreativeModeTabs.COMBAT)
            .icon(() -> new ItemStack(Items.ENCHANTED_BOOK))
            .displayItems((parameters, output) -> {
                // 从当前世界注册表读取模组附魔，每个等级分别生成一本附魔书。
                parameters.holders().lookupOrThrow(Registries.ENCHANTMENT).listElements()
                        .filter(enchantment -> enchantment.key().identifier().getNamespace().equals(MODID))
                        .forEach(enchantment -> {
                            for (int level = 1; level <= enchantment.value().getMaxLevel(); level++) {
                                ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
                                ItemEnchantments.Mutable stored = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
                                stored.set(enchantment, level);
                                book.set(DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
                                output.accept(book);
                            }
                        });
            }).build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> WEAPONS_TAB = CREATIVE_MODE_TABS.register("weapons", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.endbound_ember.weapons"))
            .withTabsBefore(ENCHANTMENTS_TAB.getKey())
            .icon(() -> DAWN_SPEAR.get().getDefaultInstance())
            .displayItems((parameters, output) -> output.accept(DAWN_SPEAR.get()))
            .build());

    // The constructor for the mod class is the first code that is run when your mod is loaded.
    // FML will recognize some parameter types like IEventBus or ModContainer and pass them in automatically.
    public EndboundEmber(IEventBus modEventBus, ModContainer modContainer) {
        // Register the commonSetup method for modloading
        modEventBus.addListener(this::commonSetup);

        // Register the Deferred Register to the mod event bus so items get registered
        ITEMS.register(modEventBus);
        // Register the Deferred Register to the mod event bus so tabs get registered
        CREATIVE_MODE_TABS.register(modEventBus);

        // Register ourselves for server and other game events we are interested in.
        // Note that this is necessary if and only if we want *this* class (EndboundEmber) to respond directly to events.
        // Do not add this line if there are no @SubscribeEvent-annotated functions in this class, like onServerStarting() below.
        NeoForge.EVENT_BUS.register(this);

        // Register the item to a creative tab
        modEventBus.addListener(this::addCreative);

        // 注册钢筋铁骨冲刺的网络包
        modEventBus.addListener(FlywheelDashPayload::register);

        // Register our mod's ModConfigSpec so that FML can create and load the config file for us
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        // Some common setup code
        LOGGER.info("HELLO FROM COMMON SETUP");

        if (Config.LOG_DIRT_BLOCK.getAsBoolean()) {
            LOGGER.info("DIRT BLOCK >> {}", BuiltInRegistries.BLOCK.getKey(Blocks.DIRT));
        }

        LOGGER.info("{}{}", Config.MAGIC_NUMBER_INTRODUCTION.get(), Config.MAGIC_NUMBER.getAsInt());

        Config.ITEM_STRINGS.get().forEach((item) -> LOGGER.info("ITEM >> {}", item));
    }

    // 保留晨曦长矛在原版战斗用品分区中的入口。
    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        // 将晨曦长矛加入原版「战斗用品」创造模式标签页
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(DAWN_SPEAR);
        }
    }

    // You can use SubscribeEvent and let the Event Bus discover methods to call
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        // Do something when the server starts
        LOGGER.info("HELLO from server starting");
    }
}
