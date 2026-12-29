package dev.sableorbits;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpacecraftTest {
    @Test void eclipseAndBrownout() {
        var power = new PowerBus();
        power.restore(50);
        power.sample(4, 2, 1, false, true);
        power.sample(8, 2, 1, false, true);
        assertEquals(85.7, power.charge, 1e-9);
        power.sample(8, 2, 1, false, true);
        assertEquals(85.7, power.charge, 1e-9);
        assertTrue(power.spend(5.4));
        power.sample(12, 2, 1, true, true);
        assertEquals(0, power.generated);
        assertEquals(28.5, power.draw, 1e-9);
        assertEquals(80, power.charge, 1e-9);
        assertFalse(power.spend(81));
        assertEquals(0.5, power.supply(160), 1e-9);
        assertEquals(0, power.supply(1));
        power.sample(10000, 1, 1, false, false);
        assertEquals(18, power.charge);
        power.restore(Double.NaN);
        assertEquals(0, power.charge);
        assertFalse(power.spend(-1));
    }

    @Test void shortestPoweredRelayAvoidsOpaquePlanet() {
        var a = new Vector3d(-20, 0, 0);
        var b = new Vector3d(20, 0, 0);
        var relay = new RadioPath.Node(new Vector3d(0, 30, 0), new PowerBus());
        var nodes = List.of(relay);
        java.util.function.BiPredicate<Vector3d, Vector3d> visible = (x, y) -> x.y > 0 || y.y > 0;
        assertNull(RadioPath.find(a, b, List.of(), 1, visible));
        assertEquals(List.of(relay.power()), RadioPath.find(a, b, nodes, 1, visible));
        relay.power().restore(0.5);
        assertNull(RadioPath.find(a, b, nodes, 1, visible));
        assertEquals(List.of(), RadioPath.find(a, b, nodes, 1, (x, y) -> true));
    }

    @Test void repeaterRangeHasFiniteHopBudget() {
        var nodes = new java.util.ArrayList<RadioPath.Node>();
        for (int i = 1; i <= 7; i++)
            nodes.add(new RadioPath.Node(new Vector3d(i * RadioPath.RANGE, 0, 0), new PowerBus()));
        var from = new Vector3d();
        var to = new Vector3d(7 * RadioPath.RANGE, 0, 0);
        assertEquals(6, RadioPath.find(from, to, nodes, 1, (x, y) -> true).size());
        assertNull(RadioPath.find(from, to.add(1, 0, 0), nodes, 1, (x, y) -> true));
    }

    @Test void repeatedSavesMatchUninterruptedSimulation() {
        var pos = new Vector3d(80000, 128, 128);
        var speed = new Vector3d(0.125, 0, 0);
        var uninterrupted = new OrbitPrecision(pos, speed);
        var loaded = new OrbitPrecision(pos, speed);
        for (int i = 0; i < 10000; i++) {
            var dv = new Vector3d(1e-10, 0, 0);
            uninterrupted.kick(new Vector3d(dv), 1);
            loaded.kick(dv, 1);
            speed.x = (float)(speed.x + dv.x);
            pos.x = (float)(pos.x + speed.x * 0.01);
            boolean move = uninterrupted.finish(pos, speed, 0.01, 4);
            assertEquals(move, loaded.finish(pos, speed, 0.01, 4));
            if (move) pos.x = (float) loaded.position.x;
            loaded = OrbitPrecision.restore(loaded.encode(), pos, speed);
            assertNotNull(loaded);
            assertArrayEquals(uninterrupted.encode(), loaded.encode());
        }
        assertEquals(0.125001, loaded.velocity.x + loaded.remainder.x, 1e-11);
        assertEquals(80012.50005, loaded.position.x, 1e-7);
        assertNull(OrbitPrecision.restore(loaded.encode(), pos, new Vector3d(8)));
        assertNull(OrbitPrecision.restore(loaded.encode(), new Vector3d(), speed));
        var bad = loaded.encode();
        bad[6] = Double.doubleToLongBits(Double.NaN);
        assertNull(OrbitPrecision.restore(bad, pos, speed));
    }
}
