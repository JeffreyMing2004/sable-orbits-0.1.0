package dev.sableorbits;

import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.LuaThread;
import org.squiddev.cobalt.lib.CoreLibraries;
import org.squiddev.cobalt.compiler.LoadState;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FlightComputerTest {
    @Test
    void bundledLuaControlsArbitration() {
        var guidance = new Guidance();
        var normal = guidance.update("orbit", true, "level", 4, 3, true, 2, 12, 16);
        assertEquals(0, normal.steer());
        assertTrue(normal.level() && normal.damping() > 0);
        var hazard = guidance.update("orbit", true, "level", -2, 0.2, true, 2, 12, 16);
        assertEquals(1, hazard.steer());
        var manual = guidance.update("impact", false, "free", -3, 1, true, 20, 5, 16);
        assertEquals(5, manual.speed());
        assertEquals(0, manual.steer());
        assertEquals(0, manual.damping());
        var missing = guidance.update("impact", true, "damp", 3, 3, false, 0, 8, 16);
        assertEquals("orbit", missing.mode());
        var close = guidance.update("rendezvous", true, "level", 4, 1, true, 1, 12, 16);
        assertTrue(close.speed() < 1);
    }

    @Test
    void sweepRejectsDivergenceAndFindsHeadOnEscape() {
        var sensor = new Proximity();
        var id = UUID.randomUUID();
        sensor.reset(new Vector3d(), new Vector3d(5, 0, 0), 1.5);
        sensor.check(id, new Vector3d(-6, 0, 0), new Vector3d(), 1);
        sensor.check(id, new Vector3d(10, 5, 0), new Vector3d(), 1);
        assertNull(sensor.threat);
        sensor.check(id, new Vector3d(10, 0, 0), new Vector3d(), 1);
        assertEquals(id, sensor.threat);
        assertEquals(2, sensor.eta);
        assertTrue(sensor.clearance < 0);
        assertEquals(1, sensor.escape.length(), 1e-10);
        assertEquals(0, sensor.escape.x, 1e-10);
    }

    @Test
    void customOrbitPreservesApsidesAndAreaRate() {
        double min = StationKeeping.orbitRadius(100, 0.4, 0);
        double max = StationKeeping.orbitRadius(100, 0.4, Math.PI);
        assertEquals(60, min, 1e-8);
        assertEquals(140, max, 1e-8);
        assertEquals(StationKeeping.angularRate(1, 100, 0.4, min) * min * min,
                StationKeeping.angularRate(1, 100, 0.4, max) * max * max, 1e-8);
    }

    @Test
    void examplesCompileWithCobalt() throws Exception {
        var state = new LuaState();
        try (var programs = Files.list(Path.of("src/main/resources/data/computercraft/lua/rom/programs/orbits"))) {
            var files = programs.toList();
            assertTrue(files.size() >= 10);
            assertFalse(files.stream().anyMatch(f -> f.getFileName().toString().equals("labflight.lua")));
            for (var file : files) try (var stream = Files.newInputStream(file)) {
                LoadState.load(state, stream, "@" + file.getFileName(), state.globals());
            }
        }
        for (var name : List.of("labflight", "labdesk")) {
            try (var stream = getClass().getResourceAsStream("/dev/sableorbits/showcase/" + name + ".lua")) {
                assertNotNull(stream);
                LoadState.load(state, stream, "@" + name + ".lua", state.globals());
            }
        }
    }

    @Test
    void receiverRequiresLocalPolicyAndHonorsItsDecisions() throws Exception {
        var lua = new LuaState();
        CoreLibraries.standardGlobals(lua);
        String program = Files.readString(Path.of("src/main/resources/data/computercraft/lua/rom/programs/orbits/onboard.lua"));
        String source = "local onboard = function(...)\n" + program + "\nend\n" + """
                local sent, opened, calls = {}, false, 0
                print, printError = function() end, error
                table.unpack = table.unpack or unpack
                orbit = {
                    isOnboard = function() return true end,
                    capture = function(band, w, h)
                        assert(band == "optical" and w == 6144 and h == 3456)
                        calls = calls + 1
                        return 17
                    end
                }
                satcom = {
                    open = function() opened = true end,
                    close = function() opened = false end,
                    transmit = function(ch, reply, msg) table.insert(sent, msg) end
                }
                local requests = {"1 key capture optical 6144 3456", "2 bad capture optical 1 1", "3 key impact earth"}
                os = {pullEventRaw = function()
                    if #requests == 0 then return "terminate" end
                    return "satcom_message", 4815, 7000, table.remove(requests, 1), "link"
                end}
                loadfile = function() return nil, "missing policy" end
                assert(not pcall(onboard, "4815") and not opened)
                loadfile = function() return function() return function(ch, reply, key, op)
                    return key == "key" and op == "capture"
                end end end
                onboard("4815")
                assert(calls == 1 and #sent == 1 and sent[1] == "1 ok 17" and not opened)
                """;
        var stream = new ByteArrayInputStream(source.getBytes(StandardCharsets.UTF_8));
        LuaThread.runMain(lua, LoadState.load(lua, stream, "@authorization", lua.globals()));
    }

    private static CameraFrame frame(CameraFrame.Band band, int w, int h) {
        return new CameraFrame(band, w, h, 60, new Vector3d(), new Quaterniond(), new Vector3d(2, 0, 10));
    }

    private static CameraFrame.Cube box(double z, int color) {
        return new CameraFrame.Cube(new Vector3d(0, 0, z), new Quaterniond(), new Vector3d(1), -1, color, false);
    }

    @Test
    void differentBandsOcclusionAndBounds() throws Exception {
        var colors = new HashSet<Integer>();
        for (var band : CameraFrame.Band.values()) {
            var photo = frame(band, 96, 54).render(List.of(box(-4, 0x40afff), box(-8, 0xff3333), box(5, 0xff0000)));
            int pixel = ImageIO.read(new ByteArrayInputStream(photo.png())).getRGB(48, 27);
            if (band == CameraFrame.Band.OPTICAL) assertTrue((pixel & 255) > (pixel >> 16 & 255));
            assertTrue(colors.add(pixel));
            assertEquals(48, photo.preview().getFirst().length());
            assertEquals(18, photo.preview().size());
            assertEquals(160 * 90 * 3, photo.print().length);
            int center = (45 * 160 + 80) * 3;
            int rgb = (photo.print()[center] & 255) << 16 | (photo.print()[center + 1] & 255) << 8
                    | (photo.print()[center + 2] & 255);
            assertEquals(pixel & 0xffffff, rgb);
        }
        assertThrows(IllegalArgumentException.class, () -> frame(CameraFrame.Band.OPTICAL, 6145, 3456));
        assertThrows(IllegalArgumentException.class, () -> frame(CameraFrame.Band.OPTICAL, 6144, 3457));
    }

    @Test
    void sixKOpticalExposureRoundTrips() throws Exception {
        var planet = new CameraFrame.Cube(new Vector3d(0, 0, -3), new Quaterniond().rotateY(0.3),
                new Vector3d(0.7), Celestial.EARTH.ordinal(), 0, false);
        var photo = frame(CameraFrame.Band.OPTICAL, 6144, 3456).render(List.of(planet));
        var image = ImageIO.read(new ByteArrayInputStream(photo.png()));
        assertEquals(6144, image.getWidth());
        assertEquals(3456, image.getHeight());
        assertNotEquals(image.getRGB(0, 0), image.getRGB(3072, 1728));
        Files.write(Path.of("build/test-exposure.png"), photo.png());
    }
}
