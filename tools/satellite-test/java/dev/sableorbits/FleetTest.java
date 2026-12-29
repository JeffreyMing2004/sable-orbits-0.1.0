package dev.sableorbits;

import dan200.computercraft.shared.computer.blocks.AbstractComputerBlockEntity;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.ticket.SubLevelLoadingTicketType;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;

final class FleetTest {
    static void run(GameTestHelper h, ServerLevel space, ServerSubLevelContainer container, SolarSystem solar) {
        var ship = Fleet.launch(space, container, solar, 1);
        h.assertTrue(ship != null && ship == Fleet.launch(space, container, solar, 1), "Duplicate or missing ship");
        // This test has no tracking player in space. Keep the plot ticking only during the test.
        container.addForceLoadTicket(ship, SubLevelLoadingTicketType.COMMAND_FORCED, Unit.INSTANCE);
        var route = Fleet.get(space).route(ship);
        var console = ship.getPlot().getCenterBlock();
        var computer = (AbstractComputerBlockEntity) space.getBlockEntity(console);
        var barrel = (BarrelBlockEntity) space.getBlockEntity(console.offset(FleetHull.BUNKER));
        // No player tracks this area. ServerLevel.getEntities excludes entities in hidden chunks.
        var manifest = ship.getUserDataTag();
        var pilot = manifest.hasUUID(FleetHull.PILOT) ? manifest.getUUID(FleetHull.PILOT) : null;
        System.out.println("FLEET_BOARD pilot=" + pilot + " id=" + ship.getUniqueId() + " mass="
                + ship.getMassTracker().getMass() + " position=" + ship.logicalPose().position());
        h.runAfterDelay(210, () -> {
            int lava = 0;
            int powered = 0;
            for (var face : Direction.values()) {
                var engine = (ThrusterEntity) space.getBlockEntity(FleetHull.nozzle(console, route.size(), face));
                h.assertTrue(engine != null && engine.advanced && !engine.creative(), "Missing lava thruster " + face);
                System.out.println("FLEET_PORT " + face + " rpm=" + engine.getSpeed() + " tank="
                        + engine.tank.getFluidAmount() + " throttle=" + engine.throttle());
                lava += engine.tank.getFluidAmount();
                if (Math.abs(engine.getSpeed()) > 0) powered++;
            }
            System.out.println("FLEET_TEST size=" + route.size() + " CC=" + computer.getComputerID()
                    + " powered=" + powered + " lava=" + lava + " pilot=" + pilot
                    + " position=" + ship.logicalPose().position());
            h.assertTrue(barrel.countItem(Items.LAVA_BUCKET) == route.size().buckets, "Missing lava reserve");
            h.assertTrue(pilot != null, "No seated villager pilot");
            h.assertTrue(computer.getServerComputer() != null && computer.getServerComputer().isOn(), "Console not running");
            h.assertTrue(powered == 6 && lava < 6 * ThrusterEntity.CAPACITY, "CC pilot failed to burn lava");
            container.removeForceLoadTicket(ship, SubLevelLoadingTicketType.COMMAND_FORCED, Unit.INSTANCE);
        });
    }
}
