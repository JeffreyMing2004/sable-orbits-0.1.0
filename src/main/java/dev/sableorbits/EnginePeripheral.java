package dev.sableorbits;

import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import net.minecraft.server.level.ServerLevel;

import java.util.Locale;
import java.util.Map;

public final class EnginePeripheral implements IPeripheral {
    private final ThrusterEntity engine;

    EnginePeripheral(ThrusterEntity engine) {
        this.engine = engine;
    }

    @Override public String getType() { return "orbit_thruster"; }
    @Override public boolean equals(IPeripheral other) {
        return other instanceof EnginePeripheral peripheral && engine == peripheral.engine;
    }

    private void check(boolean writing) throws LuaException {
        if (engine.isRemoved() || !(engine.getLevel() instanceof ServerLevel)) throw new LuaException("Detached");
        if (writing && !engine.advanced) throw new LuaException("Enable advanced mode on the thruster first");
        engine.identify();
    }

    @LuaFunction(mainThread = true)
    public final Map<String, Object> status() throws LuaException {
        check(false);
        double force = (engine.creative() ? ThrusterEntity.CREATIVE_FORCE : ThrusterEntity.MAX_FORCE)
                * engine.output() / 100.0;
        return Map.ofEntries(Map.entry("id", EngineNames.id(engine.serial)), Map.entry("alias", engine.alias),
                Map.entry("advanced", engine.advanced), Map.entry("creative", engine.creative()),
                Map.entry("rpm", engine.getSpeed()), Map.entry("lava", engine.tank.getFluidAmount()),
                Map.entry("power", engine.throttle()), Map.entry("output", engine.output()), Map.entry("force", force),
                Map.entry("localThrust", engine.local()),
                Map.entry("nozzle", engine.getBlockState().getValue(ThrusterBlock.FACING).getName()));
    }

    @LuaFunction(mainThread = true)
    public final void setAlias(String alias) throws LuaException {
        check(true);
        if (!EngineNames.get((ServerLevel) engine.getLevel()).rename(engine, alias.toLowerCase(Locale.ROOT)))
            throw new LuaException("Alias taken or invalid (use [a-z][a-z0-9_-]{0,23} or empty to clear)");
    }

    @LuaFunction(mainThread = true)
    public final void setThrottle(IArguments args) throws LuaException {
        check(true);
        engine.configure(power(args), args.optBoolean(1, engine.local()));
    }

    @LuaFunction(mainThread = true)
    public final void pulse(IArguments args) throws LuaException {
        check(true);
        int ticks = args.getInt(1);
        if (ticks < 1 || ticks > 1200) throw new LuaException("Expected 1..1200 ticks");
        engine.pulse(power(args), ticks);
    }

    @LuaFunction(mainThread = true)
    public final void stop() throws LuaException {
        check(true);
        engine.configure(0, engine.local());
    }

    private int power(IArguments args) throws LuaException {
        double power = args.getFiniteDouble(0);
        if (power < 0 || power > 100) throw new LuaException("Expected 0..100 percent");
        return (int) Math.round(power);
    }
}
