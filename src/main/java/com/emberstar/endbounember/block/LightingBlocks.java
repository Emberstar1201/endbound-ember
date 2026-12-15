package com.emberstar.endbounember.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

public final class LightingBlocks {
    public static final int MAX_RANGE = 42;
    private static volatile Map<Block, Integer> rangeBonuses = Map.of();

    private LightingBlocks() {}

    /** Queues entries without accessing the mod class during static initialization. */
    public static void register(IEventBus modBus, DeferredRegister.Blocks blocks, DeferredRegister.Items items,
                                DeferredRegister<CreativeModeTab> tabs) {
        Map<DeferredBlock<Block>, Integer> lights = new LinkedHashMap<>();
        add(lights, blocks, items, "glowstone", () -> Blocks.GLOWSTONE, Block::new);
        add(lights, blocks, items, "sea_lantern", () -> Blocks.SEA_LANTERN, Block::new);
        add(lights, blocks, items, "shroomlight", () -> Blocks.SHROOMLIGHT, Block::new);
        add(lights, blocks, items, "jack_o_lantern", () -> Blocks.JACK_O_LANTERN, DirectionalLampBlock::new);
        add(lights, blocks, items, "ochre_froglight", () -> Blocks.OCHRE_FROGLIGHT, RotatedPillarBlock::new);
        add(lights, blocks, items, "verdant_froglight", () -> Blocks.VERDANT_FROGLIGHT, RotatedPillarBlock::new);
        add(lights, blocks, items, "pearlescent_froglight", () -> Blocks.PEARLESCENT_FROGLIGHT, RotatedPillarBlock::new);
        add(lights, blocks, items, "beacon", () -> Blocks.BEACON, Block::new);
        add(lights, blocks, items, "redstone_lamp", () -> Blocks.REDSTONE_LAMP, RedstoneLampBlock::new);
        add(lights, blocks, items, "copper_bulb", () -> Blocks.COPPER_BULB, CopperBulbBlock::new);
        add(lights, blocks, items, "exposed_copper_bulb", () -> Blocks.EXPOSED_COPPER_BULB, CopperBulbBlock::new);
        add(lights, blocks, items, "weathered_copper_bulb", () -> Blocks.WEATHERED_COPPER_BULB, CopperBulbBlock::new);
        add(lights, blocks, items, "oxidized_copper_bulb", () -> Blocks.OXIDIZED_COPPER_BULB, CopperBulbBlock::new);

        DeferredBlock<Block> icon = lights.keySet().iterator().next();
        tabs.register("lighting", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.endbound_ember.lighting"))
                .icon(icon::toStack)
                .displayItems((parameters, output) -> lights.keySet().forEach(output::accept))
                .build());

        // DeferredRegister inserts its blocks at NORMAL; publish only registered instances.
        modBus.addListener(EventPriority.LOWEST, (RegisterEvent event) -> {
            if (event.getRegistryKey().equals(Registries.BLOCK)) {
                Map<Block, Integer> registered = new IdentityHashMap<>();
                lights.forEach((light, bonus) -> registered.put(light.get(), bonus));
                rangeBonuses = Collections.unmodifiableMap(registered);
            }
        });
    }

    public static boolean isPenetrating(BlockState state) {
        return rangeBonuses.containsKey(state.getBlock());
    }

    public static int rangeBonus(BlockState state) {
        return rangeBonuses.getOrDefault(state.getBlock(), 0);
    }

    private static void add(Map<DeferredBlock<Block>, Integer> lights, DeferredRegister.Blocks blocks,
                            DeferredRegister.Items items, String material, Supplier<Block> original,
                            Function<BlockBehaviour.Properties, Block> factory) {
        for (int bonus = 50; bonus <= 200; bonus += 50) {
            String suffix = bonus == 50 ? "" : "_range_" + bonus;
            DeferredBlock<Block> block = blocks.register("penetrating_" + material + suffix,
                    () -> factory.apply(BlockBehaviour.Properties.ofFullCopy(original.get())));
            items.registerSimpleBlockItem(block);
            lights.put(block, bonus);
        }
    }

    /** Keeps the pumpkin's placement and model orientation without summoning golems. */
    private static final class DirectionalLampBlock extends HorizontalDirectionalBlock {
        private static final MapCodec<DirectionalLampBlock> CODEC = simpleCodec(DirectionalLampBlock::new);

        private DirectionalLampBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected MapCodec<DirectionalLampBlock> codec() {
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
            return rotate(state, mirror.getRotation(state.getValue(FACING)));
        }
    }
}
