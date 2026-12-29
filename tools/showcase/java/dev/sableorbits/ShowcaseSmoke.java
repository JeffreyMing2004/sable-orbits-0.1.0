package dev.sableorbits;

import dan200.computercraft.shared.computer.blocks.AbstractComputerBlockEntity;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Opt-in only. Drive the same keys used in the player-facing Flight Lab. */
@EventBusSubscriber(modid = SableOrbits.ID)
public final class ShowcaseSmoke {
    private static int stage;
    private static int after;

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        int tick = server.getTickCount();
        if (tick < 20 || tick < after || stage == 4) return;
        if (tick > 1400) {
            System.err.println("SHOWCASE_TIMEOUT stage=" + stage);
            server.halt(false);
            return;
        }
        var block = server.overworld().getBlockEntity(new BlockPos(0, -59, 0));
        if (!(block instanceof AbstractComputerBlockEntity pc) || pc.getServerComputer() == null) return;
        var computer = pc.getServerComputer();
        var space = server.getLevel(ResourceKey.create(Registries.DIMENSION, SableOrbits.SPACE));
        var flight = SableOrbits.system(space, SubLevelContainer.getContainer(space)).flight;
        if (tick % 100 == 0) System.out.println("SHOWCASE_STAGE " + stage + " label=" + pc.getLabel());
        if (tick % 200 == 0) {
            var screen = computer.getTerminalState().create();
            for (int line = 0; line < screen.getHeight(); line++) {
                var text = screen.getLine(line).toString().strip();
                if (!text.isEmpty()) System.out.println("SHOWCASE_DESK " + text);
            }
        }
        if (stage == 0 && "Lab linked".equals(computer.getLabel())) {
            computer.queueEvent("char", new Object[]{"3"});
            System.out.println("SHOWCASE_LINK_OK");
            stage++;
        } else if (stage == 1 && "Lab photo".equals(computer.getLabel())) {
            computer.queueEvent("char", new Object[]{"1"});
            computer.queueEvent("char", new Object[]{"2"});
            System.out.println("SHOWCASE_PHOTO_OK");
            stage++;
        } else if (stage == 2 && flight.radius == 42 && flight.eccentricity == 0.1) {
            computer.queueEvent("char", new Object[]{"8"});
            System.out.println("SHOWCASE_ORBIT_OK");
            stage++;
        } else if (stage == 3 && flight.radius == 32 && flight.eccentricity == 0) {
            stage++;
            server.saveEverything(false, true, true);
            System.out.println("SHOWCASE_COMPLETE");
            server.halt(false);
        } else return;
        after = tick + 8;
    }
}
