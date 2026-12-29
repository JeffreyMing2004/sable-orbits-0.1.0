package dev.sableorbits;

import dev.ryanhcode.sable.api.physics.PhysicsPipeline;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.joml.Vector3d;

import java.util.UUID;

/** One guidance computer per generated system. The Sable plot stores the actual build. */
final class Satellite extends SavedData {
    private static final Direction[] NOZZLES = Direction.values();
    UUID craft;
    UUID target;
    int radius = StationKeeping.DEFAULT_RADIUS;
    double phase;
    private final Vector3d position = new Vector3d();
    private final Vector3d velocity = new Vector3d();
    private final Vector3d gravity = new Vector3d();
    private final Vector3d force = new Vector3d();
    private final Vector3d scratch = new Vector3d();
    private int jets;

    static Satellite get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(Satellite::new, Satellite::load, null),
                "sable_orbits_satellite");
    }

    private static Satellite load(CompoundTag tag, HolderLookup.Provider registries) {
        Satellite flight = new Satellite();
        if (tag.hasUUID("craft")) flight.craft = tag.getUUID("craft");
        if (tag.hasUUID("target")) flight.target = tag.getUUID("target");
        flight.radius = Math.clamp(tag.getInt("radius"), 6, StationKeeping.MAX_RADIUS);
        double phase = tag.getDouble("phase");
        if (Double.isFinite(phase)) flight.phase = phase % Math.TAU;
        return flight;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (craft != null) tag.putUUID("craft", craft);
        if (target != null) tag.putUUID("target", target);
        tag.putInt("radius", radius);
        tag.putDouble("phase", phase);
        return tag;
    }

    void configure(UUID target, int radius, double phase) {
        this.target = target;
        this.radius = radius;
        this.phase = phase;
        setDirty();
    }

    void correct(ServerSubLevel body, Vector3d center, double mass, Vector3d impulse,
                 ServerSubLevel host, Celestial type, BeltData.Rock sleeping, PhysicsPipeline pipeline, double dt) {
        jets = 0;
        if (type == null || dt <= 0 || (FragmentPieces.mask(body, Celestial.SATELLITE) & 1) == 0) return;
        double hostMass;
        position.set(center);
        pipeline.getLinearVelocity(body, velocity);
        if (sleeping != null) {
            position.sub(sleeping.position());
            velocity.sub(sleeping.velocity());
            hostMass = 0.005 * Long.bitCount(sleeping.pieces());
        } else {
            if (host == null || host.isRemoved() || host.getMassTracker().isInvalid()) return;
            hostMass = host.getMassTracker().getMass();
            host.logicalPose().transformPosition(scratch.set(host.getMassTracker().getCenterOfMass()));
            position.sub(scratch);
            velocity.sub(pipeline.getLinearVelocity(host, scratch));
        }
        if (!(hostMass > 0 && Double.isFinite(hostMass)) || !position.isFinite() || !velocity.isFinite()) return;
        double rate = StationKeeping.rate(type, hostMass, mass, radius);
        gravity.set(impulse).div(mass * dt);
        StationKeeping.thrust(position, velocity, gravity, mass, radius, phase, rate, force);
        if (!force.isFinite()) return;
        phase = (phase + rate * dt) % Math.TAU;
        setDirty();
        // Combine the six axial thrusters into one linear impulse at the live mass center.
        impulse.fma(dt, force);
        body.logicalPose().transformNormalInverse(force);
        for (Direction face : NOZZLES) {
            double component = force.x * face.getStepX() + force.y * face.getStepY() + force.z * face.getStepZ();
            if (component < -1e-6) jets |= 1 << face.ordinal();
        }
    }

    int jets() {
        return jets;
    }
}
