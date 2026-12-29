package dev.sableorbits;

import org.junit.jupiter.api.Test;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.LuaThread;
import org.squiddev.cobalt.compiler.LoadState;
import org.squiddev.cobalt.lib.CoreLibraries;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class FleetRouteTest {
    @Test
    void seedsCoverTheFullRangeWithoutChangingExistingRoutes() {
        var counts = new BitSet();
        for (long seed = 0; seed < 2048; seed++) {
            var routes = FleetRoute.plan(seed);
            counts.set(routes.length);
            assertArrayEquals(routes, FleetRoute.plan(seed));
        }
        assertEquals(1, counts.nextSetBit(0));
        assertEquals(101, counts.nextClearBit(1));
        assertEquals(100, counts.cardinality());
    }

    @Test
    void showcaseHasDistinctPathsSizesAndPolicies() {
        var routes = FleetRoute.plan(12619);
        assertEquals(5, routes.length);
        assertTrue(routes[0].avoids());
        assertFalse(routes[1].avoids());
        var sizes = new HashSet<FleetRoute.Size>();
        var paths = new HashSet<Double>();
        for (var route : routes) {
            sizes.add(route.size());
            assertTrue(paths.add(route.radius()));
            assertEquals(route.radius(), route.offset(900).length(), 1e-7);
            assertEquals(route.speed(), route.tangent(900).length(), 1e-7);
            assertEquals(0, route.tangent(900).dot(route.offset(900)), 1e-7);
            assertTrue(Math.abs(route.offset(900).y) <= 28);
        }
        assertEquals(3, sizes.size());
    }

    @Test
    void actualPilotCanSelectAvoidanceOrDirectFlight() throws Exception {
        var lua = new LuaState();
        CoreLibraries.standardGlobals(lua);
        var program = Files.readString(Path.of("src/main/resources/dev/sableorbits/pilot.lua"));
        var source = """
                local result
                local zero = {x=0,y=0,z=0}
                convoy = {
                    fix=function()
                        return {position=zero, velocity=zero, target=zero, targetVelocity={x=0.5,y=0,z=0},
                                escape={x=0,y=1,z=0}, mass=100}
                    end,
                    burn=function(x,y,z)
                        result={x=x,y=y,z=z}
                        coroutine.yield()
                    end,
                }
                local function pilot(avoid)
                    local gain=1
                """ + program + """
                end
                for _,avoid in ipairs({true,false}) do
                    assert(coroutine.resume(coroutine.create(pilot),avoid))
                    assert(result.x==50 and result.z==0)
                    assert(result.y==(avoid and 128 or 0))
                end
                """;
        var stream = new ByteArrayInputStream(source.getBytes(StandardCharsets.UTF_8));
        LuaThread.runMain(lua, LoadState.load(lua, stream, "@test-pilot", lua.globals()));
    }
}
