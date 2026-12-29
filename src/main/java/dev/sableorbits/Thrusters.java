package dev.sableorbits;

import com.simibubi.create.api.stress.BlockStressValues;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

final class Thrusters {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SableOrbits.ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SableOrbits.ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SableOrbits.ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, SableOrbits.ID);

    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, SableOrbits.ID);

    static final DeferredBlock<GravityBlock> GENERATOR = BLOCKS.register("gravity_generator",
            () -> new GravityBlock(BlockBehaviour.Properties.of().strength(4, 8).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops().lightLevel(state -> 6)));
    static final Supplier<BlockEntityType<GravityGenerator>> GENERATOR_ENTITY = ENTITIES.register("gravity_generator",
            () -> BlockEntityType.Builder.of(GravityGenerator::new, GENERATOR.get()).build(null));
    static final Supplier<MenuType<GravityMenu>> GENERATOR_MENU = MENUS.register("gravity_generator",
            () -> new MenuType<>(GravityMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final DeferredBlock<ThrusterBlock> LAVA = BLOCKS.register("thruster", ThrusterBlock::new);
    static final DeferredBlock<ThrusterBlock> CREATIVE = BLOCKS.register("creative_thruster", ThrusterBlock::new);
    static final Supplier<BlockEntityType<ThrusterEntity>> ENTITY = ENTITIES.register("thruster",
            () -> BlockEntityType.Builder.of(ThrusterEntity::new, LAVA.get(), CREATIVE.get()).build(null));
    static final Supplier<MenuType<SatelliteMenu>> SATELLITE_MENU = MENUS.register("satellite",
            () -> new MenuType<>(SatelliteMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final Supplier<MenuType<ThrusterMenu>> MENU = MENUS.register("thruster",
            () -> new MenuType<>(ThrusterMenu::new, FeatureFlags.DEFAULT_FLAGS));

    static void register(IEventBus bus) {
        ITEMS.registerSimpleBlockItem(GENERATOR);
        ITEMS.registerSimpleBlockItem(LAVA);
        ITEMS.registerSimpleBlockItem(CREATIVE);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        bus.addListener(Thrusters::capabilities);
        bus.addListener(Thrusters::stress);
        GravityFields.TYPES.register(bus);
        if (ModList.get().isLoaded("computercraft")) bus.addListener(GravityPeripheral::register);
        TABS.register("equipment", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.sable_orbits.equipment"))
                .icon(() -> LAVA.get().asItem().getDefaultInstance())
                .displayItems((params, output) -> {
                    output.accept(LAVA.get());
                    output.accept(CREATIVE.get());
                    output.accept(GENERATOR.get());
                    output.accept(Workshop.FABRICATOR.get());
                    output.accept(Workshop.KIT.get());
                    output.accept(PhotoPrinter.BLOCK.get());
                }).build());
        TABS.register(bus);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ENTITY.get(),
                (engine, side) -> engine.creative() ? null : engine.tank);
    }

    private static void stress(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            BlockStressValues.IMPACTS.register(LAVA.get(), () -> 8);
            BlockStressValues.IMPACTS.register(CREATIVE.get(), () -> 1);
        });
    }

    private Thrusters() {}
}
