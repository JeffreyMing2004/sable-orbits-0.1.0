package dev.sableorbits;

import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.io.IOException;

/** Only the downloadable teaching save contains this one-use marker. */
@EventBusSubscriber(modid = SableOrbits.ID)
public final class Showcase extends SavedData {
    private boolean ready;

    private static Showcase load(CompoundTag tag, HolderLookup.Provider provider) {
        var state = new Showcase();
        state.ready = tag.getInt("version") != 1 || tag.getBoolean("ready");
        return state;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("version", 1);
        tag.putBoolean("ready", ready);
        return tag;
    }

    @SubscribeEvent
    public static void install(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (server.getTickCount() != 3) return;
        var ground = server.overworld();
        var marker = ground.getDataStorage().get(new Factory<>(Showcase::new, Showcase::load, null),
                "sable_orbits_flight_lab");
        if (marker == null || marker.ready || ground.getSeed() != 12619) return;
        var space = server.getLevel(ResourceKey.create(Registries.DIMENSION, SableOrbits.SPACE));
        if (space == null || !ModList.get().isLoaded("computercraft")) {
            LogUtils.getLogger().warn("Flight Lab needs CC: Tweaked and the Space dimension");
            return;
        }

        var container = SubLevelContainer.getContainer(space);
        if (container == null) return;
        var solar = SableOrbits.system(space, container);
        solar.generate(container);
        var craft = solar.find(container, Celestial.SATELLITE);
        if (craft == null) return;
        var anchor = craft.getPlot().getCenterBlock();
        var origin = new BlockPos(0, -61, 0);
        // Avoid replacing a player's work after an interrupted first launch.
        if (!ground.isEmptyBlock(origin.above(2)) || !space.isEmptyBlock(anchor.below())) return;
        try {
            ShowcaseLab.install(ground, origin, space, anchor);
            marker.ready = true;
            marker.setDirty();
            LogUtils.getLogger().info("Sable Orbits Flight Lab installed");
        } catch (IOException e) {
            LogUtils.getLogger().error("Flight Lab could not write the example programs", e);
        }
    }
}
