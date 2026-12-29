package dev.sableorbits;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import io.netty.buffer.Unpooled;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.sableorbits.SatelliteMenu.Action.*;

@GameTestHolder("minecraft")
@PrefixGameTestTemplate(false)
public class SatelliteGameTest {
    @GameTest(template = "end_city/base_floor", timeoutTicks = 450)
    public static void satellite(GameTestHelper h) {
        var level = h.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, SableOrbits.SPACE));
        h.assertTrue(level != null, "Space dimension missing");
        var container = SubLevelContainer.getContainer(level);
        var solar = SableOrbits.system(level, container);
        solar.generate(container);
        solar.generate(container);
        var craft = solar.find(container, Celestial.SATELLITE);
        var earth = solar.find(container, Celestial.EARTH);
        h.assertTrue(craft != null && earth != null, "Launch failed");
        var at = craft.getPlot().getCenterBlock();
        var mass = craft.getMassTracker().getMass();
        h.assertTrue(FragmentPieces.mask(craft, Celestial.SATELLITE) == 7, "Incorrect shape");
        h.assertTrue(solar.snapshot(container).entries().stream().filter(e -> e.type() == Celestial.SATELLITE).count() == 1, "Duplicate");
        h.assertTrue(solar.targets(container).size() > 2000, "Incomplete targets");
        h.assertTrue(Math.abs(SableOrbits.center(craft).distance(SableOrbits.center(earth)) - 32) < 0.1, "Launch radius");
        System.out.println("SATELLITE_LAUNCH_MASS " + mass);
        level.setBlockAndUpdate(at.above(), Blocks.OBSIDIAN.defaultBlockState());
        var player = FakePlayerFactory.getMinecraft(level);
        var center = SableOrbits.center(craft);
        player.setPos(center.x, center.y, center.z + 2);
        var menu = new SatelliteMenu(1, solar, craft, at);
        h.assertTrue(menu.stillValid(player), "Menu reach");
        h.assertTrue(!menu.clickMenuButton(player, -1), "Accepted invalid button");
        for (int i = 0; i < 4; i++) {
            h.assertTrue(menu.clickMenuButton(player, PLUS_ONE.ordinal()), "Radius edit failed");
        }
        h.assertTrue(menu.clickMenuButton(player, FORWARD_30.ordinal()), "Phase edit failed");
        h.assertTrue(solar.flight.radius == 32, "Committed before apply");
        h.assertTrue(menu.clickMenuButton(player, APPLY.ordinal()), "Apply failed");
        h.assertTrue(solar.flight.radius == 36, "Incorrect radius");
        var frame = solar.snapshot(container);
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            SystemSnapshot.CODEC.encode(buf, frame);
            h.assertTrue(SystemSnapshot.CODEC.decode(buf).equals(frame), "Snapshot roundtrip failed");
        } finally {
            buf.release();
        }
        h.runAfterDelay(240, () -> {
            var radius = SableOrbits.center(craft).distance(SableOrbits.center(earth));
            System.out.println("SATELLITE_BUILT_MASS " + craft.getMassTracker().getMass() + " RADIUS " + radius);
            h.assertTrue(craft.getMassTracker().getMass() > mass, "Payload has no mass");
            h.assertTrue(Math.abs(radius - 36) < 0.2, "Orbit not restored");
            h.succeed();
        });
    }
}
