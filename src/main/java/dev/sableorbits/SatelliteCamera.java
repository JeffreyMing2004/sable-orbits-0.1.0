package dev.sableorbits;

import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.nbt.CompoundTag;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executors;

/** Single exposure slot per craft. Only immutable snapshots reach the worker. */
final class SatelliteCamera {
    private static final int CHUNK = 12288;
    private static final java.util.concurrent.Executor WORKER = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("Sable Orbits camera").daemon(true).priority(Thread.MIN_PRIORITY).factory());
    private CameraFrame frame;
    private CompletableFuture<CameraFrame.Photo> job;
    private long tick;
    private int serial;
    private CompoundTag lastPrint;

    void loadPrint(CompoundTag tag) {
        if (!tag.contains("print")) return;
        lastPrint = tag.getCompound("print");
        serial = lastPrint.getInt("id");
    }

    CompoundTag printable() {
        if (job == null || !job.isDone() || job.isCompletedExceptionally()) return lastPrint;
        if (lastPrint == null || lastPrint.getInt("id") != serial) {
            lastPrint = new CompoundTag();
            lastPrint.putInt("id", serial);
            lastPrint.putLong("tick", tick);
            lastPrint.putString("band", frame.band.name().toLowerCase(java.util.Locale.ROOT));
            lastPrint.putByteArray("pixels", job.join().print());
        }
        return lastPrint;
    }

    int capture(SolarSystem solar, ServerSubLevelContainer container, ServerSubLevel body,
                CameraFrame.Band band, int w, int h, double fov) {
        long now = container.getLevel().getGameTime();
        if (job != null && (!job.isDone() || now - tick < 20)) throw new IllegalArgumentException("Camera busy");
        printable();
        var rotation = new Quaterniond(body.logicalPose().orientation());
        var eye = Celestial.center(body, body.logicalPose(), 1)
                .add(rotation.transform(new Vector3d(-3.5, 3.5, -7).div(16)));
        var sun = solar.sun(container);
        var sunlight = sun == null ? null : SableOrbits.center(sun);
        var exposure = new CameraFrame(band, w, h, fov, eye, rotation, sunlight == null ? new Vector3d() : sunlight);
        List<CameraFrame.Cube> scene = new ArrayList<>();
        for (var entry : solar.snapshot(container).entries()) {
            var type = entry.type();
            if (entry.id().equals(body.getUniqueId())) continue;
            Quaterniond q = new Quaterniond(entry.rotation()).normalize();
            if (entry.side() > 0) {
                scene.add(new CameraFrame.Cube(entry.center(), q, new Vector3d(entry.side() * 0.5),
                        type == Celestial.WATER ? -1 : type.ordinal(), 0x387cce, type == Celestial.SUN));
            } else {
                var pieces = Fragments.shape(type, entry.id());
                for (int i = 0; i < pieces.size(); i++) {
                    if ((entry.pieces() & 1L << i) == 0) continue;
                    var p = pieces.get(i).offset();
                    var center = q.transform(new Vector3d(p.getX(), p.getY(), p.getZ())).add(entry.center());
                    if (type == Celestial.SATELLITE && i != 0) {
                        center.add(q.transform(new Vector3d(0, SolarTracking.OFFSET, 0)));
                        var panel = new Quaterniond(q).mul(new Quaterniond(entry.panelRotation(sunlight, p.getX())));
                        scene.add(new CameraFrame.Cube(center, panel, new Vector3d(0.5, 0.05, 0.4375), -1, 0x293b89, false));
                        continue;
                    }
                    scene.add(new CameraFrame.Cube(center, q, new Vector3d(0.5), -1,
                            type == Celestial.SATELLITE ? 0xd8dce2 : type == Celestial.ICE ? 0xbbeeff : 0x977c69, false));
                }
            }
        }
        for (var rock : solar.dormant()) {
            scene.add(new CameraFrame.Cube(new Vector3d(rock.position()), new Quaterniond(rock.rotation()),
                    new Vector3d(Math.cbrt(Long.bitCount(rock.pieces())) * 0.5), -1, 0x968576, false));
        }
        for (var ship : container.getAllSubLevels()) {
            if (ship.isRemoved() || solar.typeOf(ship) != null || ship.getMassTracker().isInvalid()) continue;
            var box = ship.boundingBox();
            scene.add(new CameraFrame.Cube(box.center(), new Quaterniond(), new Vector3d(box.maxX() - box.minX(),
                    box.maxY() - box.minY(), box.maxZ() - box.minZ()).mul(0.5), -1, 0x9bb4be, false));
        }
        tick = now;
        frame = exposure;
        job = CompletableFuture.supplyAsync(() -> {
            try {
                return exposure.render(scene);
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }, WORKER);
        return ++serial;
    }

    private void check(int id) {
        if (job == null || serial != id) throw new IllegalArgumentException("Exposure missing or replaced");
        if (job.isCompletedExceptionally()) throw new IllegalArgumentException("Camera render failed");
    }

    Map<String, Object> status(int id) {
        check(id);
        var photo = job.getNow(null);
        int bytes = photo == null ? 0 : photo.png().length;
        return Map.of("id", id, "tick", tick, "width", frame.width, "height", frame.height, "fov", frame.fov,
                "band", frame.band.name().toLowerCase(java.util.Locale.ROOT), "progress", photo == null ? frame.progress : 100,
                "bytes", bytes, "chunks", (bytes + CHUNK - 1) / CHUNK, "preview", photo == null ? List.of() : photo.preview());
    }

    byte[] read(int id, int index) {
        check(id);
        var photo = job.getNow(null);
        if (photo == null) throw new IllegalArgumentException("Exposure in progress");
        byte[] png = photo.png();
        if (index < 1 || index > (png.length + CHUNK - 1) / CHUNK) throw new IllegalArgumentException("Invalid chunk index");
        return Arrays.copyOfRange(png, (index - 1) * CHUNK, Math.min(png.length, index * CHUNK));
    }
}
