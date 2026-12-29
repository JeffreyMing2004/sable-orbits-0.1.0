package dev.sableorbits;

import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;

/** Both panel hinges sit slightly below the core's block center. */
final class SolarTracking {
    static final float HEIGHT = 6.75f / 16;
    static final float OFFSET = HEIGHT - 0.5f;

    private SolarTracking() {}

    // Resolve the Sun in the craft frame first. The local +Y face is the collector.
    static Quaternionf orientation(Vector3d sun, Vector3d core, Quaternionf craft, int wing) {
        if (sun == null) return new Quaternionf();
        Vector3d direction = sun.sub(core, new Vector3d());
        craft.transformInverse(direction);
        direction.sub(wing, OFFSET, 0);
        if (!direction.isFinite() || direction.lengthSquared() < 1e-12) return new Quaternionf();
        double yz = Math.hypot(direction.y, direction.z);
        double pitch = yz < 1e-9 ? 0 : Math.atan2(direction.z, direction.y);
        double tilt = Math.atan2(-direction.x, yz);
        // Near a half turn the float half-angle sine can round to one and lose the tilt.
        return new Quaternionf(new Quaterniond().rotateX(pitch).rotateZ(tilt));
    }
}
