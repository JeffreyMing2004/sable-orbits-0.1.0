package dev.sableorbits;

import com.mojang.logging.LogUtils;
import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.IComputerSystem;
import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.shared.computer.blocks.AbstractComputerBlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import org.joml.Vector3d;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** ComputerCraft runs a real, editable /startup.lua. Never apply velocity directly. */
public final class FleetComputer implements ILuaAPI {
    private static final Direction[] DIRECTIONS = Direction.values();
    private final IComputerSystem computer;

    private FleetComputer(IComputerSystem computer) {
        this.computer = computer;
    }

    static void register() {
        ComputerCraftAPI.registerAPIFactory(FleetComputer::new);
    }

    static void boot(ServerSubLevel body, FleetRoute route) {
        var at = body.getPlot().getCenterBlock();
        if (!(body.getLevel().getBlockEntity(at) instanceof AbstractComputerBlockEntity block)) return;
        block.setLabel("Convoy " + route.number());
        var computer = block.createServerComputer();
        try (var code = FleetComputer.class.getResourceAsStream("/dev/sableorbits/pilot.lua")) {
            if (code == null) throw new IOException("Missing pilot.lua");
            var disk = computer.createRootMount();
            if (disk.exists("startup.lua")) throw new IOException("Refusing to replace existing startup.lua");
            String config = "local avoid = " + route.avoids() + "\nlocal gain = "
                    + (0.5 + route.speed() * 0.35) + "\n";
            ByteBuffer source = StandardCharsets.UTF_8.encode(config + new String(code.readAllBytes(), StandardCharsets.UTF_8));
            try (var file = disk.openFile("startup.lua", Set.of(StandardOpenOption.CREATE, StandardOpenOption.WRITE))) {
                while (source.hasRemaining()) file.write(source);
            }
        } catch (IOException e) {
            LogUtils.getLogger().warn("Unable to install flight software on convoy {}", route.number(), e);
            return;
        }
        computer.turnOn();
    }

    @Override public String[] getNames() { return new String[]{"convoy"}; }

    private record Access(ServerSubLevel body, FleetRoute route) {
        ThrusterEntity engine(Direction facing) {
            var port = FleetHull.nozzle(body.getPlot().getCenterBlock(), route.size(), facing);
            if (body.getLevel().getBlockEntity(port) instanceof ThrusterEntity engine
                    && !engine.creative() && engine.getBlockState().getValue(ThrusterBlock.FACING) == facing) return engine;
            return null;
        }

        BarrelBlockEntity bunker() {
            var pos = body.getPlot().getCenterBlock().offset(FleetHull.BUNKER);
            return body.getLevel().getBlockEntity(pos) instanceof BarrelBlockEntity barrel ? barrel : null;
        }
    }

    private Access access() throws LuaException {
        var level = computer.getLevel();
        if (SableOrbits.isSpace(level)
                && Sable.HELPER.getContaining(level, computer.getPosition()) instanceof ServerSubLevel body
                && !body.isRemoved() && !body.getMassTracker().isInvalid()
                && body.getPlot().getCenterBlock().equals(computer.getPosition())) {
            var route = Fleet.get(level).route(body);
            if (route != null) return new Access(body, route);
        }
        throw new LuaException("Use the flight console of a generated ship");
    }

    private static Map<String, Double> xyz(Vector3d v) {
        return Map.of("x", v.x, "y", v.y, "z", v.z);
    }

    @LuaFunction(mainThread = true)
    public final Map<String, Object> fix(IArguments args) throws LuaException {
        Access a = access();
        var level = computer.getLevel();
        var container = SubLevelContainer.getContainer(level);
        var solar = SableOrbits.system(level, container);
        var primary = solar.find(container, a.route.primary());
        if (primary == null || primary.getMassTracker().isInvalid()) throw new LuaException("Patrol primary unavailable");
        var physics = container.physicsSystem().getPipeline();
        var center = SableOrbits.center(a.body);
        var motion = physics.getLinearVelocity(a.body, new Vector3d());
        var escape = new Vector3d();
        if (args.optBoolean(0, a.route.avoids())) {
            var sweep = new Proximity();
            sweep.reset(center, motion, a.route.size().halfLength + 3);
            for (var other : container.getAllSubLevels()) {
                if (other == a.body || other.isRemoved() || other.getMassTracker().isInvalid()) continue;
                if (center.distanceSquared(other.logicalPose().position()) > 160 * 160) continue;
                var contact = solar.contact(container, other.getUniqueId());
                if (contact != null) sweep.check(contact.id(), contact.center(), contact.velocity(), contact.radius());
            }
            escape.set(sweep.escape);
        }
        long tick = level.getGameTime();
        var target = a.route.offset(tick).add(SableOrbits.center(primary));
        var velocity = a.route.tangent(tick).add(physics.getLinearVelocity(primary, new Vector3d()));
        return Map.of("number", a.route.number(), "size", a.route.size().name(), "primary", a.route.primary().id(),
                "position", xyz(center), "velocity", xyz(motion), "target", xyz(target),
                "targetVelocity", xyz(velocity), "escape", xyz(escape), "mass", a.body.getMassTracker().getMass());
    }

    /** Launch records, independent of subsequent changes to the crew or startup program. */
    @LuaFunction(mainThread = true)
    public final Map<String, Object> manifest() throws LuaException {
        Access a = access();
        var data = a.body.getUserDataTag();
        String pilot = data.hasUUID(FleetHull.PILOT) ? data.getUUID(FleetHull.PILOT).toString() : "";
        return Map.of("ship", a.body.getUniqueId().toString(), "pilot", pilot,
                "number", a.route.number(), "size", a.route.size().name(), "primary", a.route.primary().id(),
                "radius", a.route.radius(), "speed", a.route.speed(), "phase", Math.toDegrees(a.route.phase()),
                "tilt", Math.toDegrees(a.route.tilt()), "avoid", a.route.avoids());
    }

    @LuaFunction(mainThread = true)
    public final Map<String, Object> fuel() throws LuaException {
        Access a = access();
        var levels = new LinkedHashMap<String, Object>();
        for (Direction face : DIRECTIONS) {
            ThrusterEntity engine = a.engine(face);
            if (engine == null) continue;
            engine.identify();
            levels.put(face.getName(), Map.of("id", EngineNames.id(engine.serial), "lava", engine.tank.getFluidAmount(),
                    "power", engine.output(), "rpm", engine.getSpeed()));
        }
        var barrel = a.bunker();
        levels.put("reserve", barrel == null ? 0 : barrel.countItem(Items.LAVA_BUCKET));
        return levels;
    }

    private static void refuel(ThrusterEntity engine, BarrelBlockEntity barrel) {
        if (barrel == null || engine.tank.getFluidAmount() > 1000) return;
        for (int i = 0; i < barrel.getContainerSize(); i++) {
            if (barrel.getItem(i).is(Items.LAVA_BUCKET) && engine.fillBucket()) {
                barrel.setItem(i, new ItemStack(Items.BUCKET));
                return;
            }
        }
    }

    /** Desired world force in N. Output expires automatically if the pilot stops. */
    @LuaFunction(mainThread = true)
    public final void burn(IArguments args) throws LuaException {
        Access a = access();
        var push = new Vector3d(args.getFiniteDouble(0), args.getFiniteDouble(1), args.getFiniteDouble(2));
        if (push.lengthSquared() > 1e12) throw new LuaException("Invalid force");
        a.body.logicalPose().transformNormalInverse(push);
        for (Direction face : DIRECTIONS) {
            ThrusterEntity engine = a.engine(face);
            if (engine == null || !engine.advanced) continue;
            double force = -(push.x * face.getStepX() + push.y * face.getStepY() + push.z * face.getStepZ());
            int power = Math.clamp(Math.round(100 * force / ThrusterEntity.MAX_FORCE), 0, 100);
            if (power > 0) {
                refuel(engine, a.bunker());
                engine.pulse(power, 20);
            } else if (engine.throttle() > 0) {
                engine.configure(0, engine.local());
            }
        }
    }
}
