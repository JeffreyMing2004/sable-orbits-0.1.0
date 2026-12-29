package dev.sableorbits;

import dev.ryanhcode.sable.api.physics.PhysicsPipeline;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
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
        flight.inclination = angle(tag, "inclination");
        flight.node = angle(tag, "node");
        double e = tag.getDouble("eccentricity");
        if (Double.isFinite(e)) flight.eccentricity = Math.clamp(e, 0, 0.85);
        return flight;
    }

    private static double angle(CompoundTag tag, String key) {
        double angle = tag.getDouble(key);
        return Double.isFinite(angle) ? angle % Math.TAU : 0;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (craft != null) tag.putUUID("craft", craft);
        if (target != null) tag.putUUID("target", target);
        tag.putInt("radius", radius);
        tag.putDouble("phase", phase);
        tag.putDouble("inclination", inclination);
        tag.putDouble("node", node);
        tag.putDouble("eccentricity", eccentricity);
        return tag;
    }

    void configure(UUID target, int radius, double phase) {
        resume();
        attitude = "level";
        tracking = null;
        avoid = true;
        inclination = node = eccentricity = 0;
        this.target = target;
        this.radius = radius;
        this.phase = phase;
        setDirty();
    }

    // Temporary overrides never survive a server restart. Keep the saved orbit as a safe return mode.
    record Sample(long tick, Vector3d position, Vector3d velocity, double mass, double flux,
                  String mission, int jets, boolean hazard) {}
    final ArrayDeque<Sample> recorder = new ArrayDeque<>(120);
    final SatelliteCamera camera = new SatelliteCamera();
    final Proximity proximity = new Proximity();
    final Vector3d command = new Vector3d(), pointing = new Vector3d(), lastForce = new Vector3d();
    final Vector3d acceleration = new Vector3d();
    final Map<UUID, SolarSystem.Contact> contacts = new LinkedHashMap<>();
    private final Guidance program = new Guidance();
    private final Vector3d rotation = new Vector3d(), desired = new Vector3d(), up = new Vector3d();
    private final Quaterniond error = new Quaterniond(), scratchRotation = new Quaterniond();
    private static final Vector3d ZERO = new Vector3d();
    private Guidance.Order order = new Guidance.Order("orbit", 0, 0, 5, true);
    String mission = "orbit", attitude = "level";
    UUID destination, tracking;
    double inclination, node, eccentricity, speed, burnSeconds;
    boolean avoid = true;
    double solarFlux;
    long sampleTick;

    void resume() {
        mission = "orbit";
        destination = null;
        burnSeconds = 0;
        order = new Guidance.Order("orbit", 0, 0, 5, true);
    }

    void update(SolarSystem system, ServerSubLevelContainer container) {
        var self = system.contact(container, craft);
        if (self == null) return;
        sampleTick = container.getLevel().getGameTime();
        contacts.clear();
        proximity.reset(self.center(), self.velocity(), Math.max(1.5, self.radius()));
        var sun = system.sun(container);
        var light = sun == null ? new Vector3d() : SableOrbits.center(sun).sub(self.center());
        double distance = light.length();
        boolean eclipse = distance < 1;
        if (!eclipse) light.div(distance);
        UUID ignored = mission.equals("impact") ? destination : null;
        for (var body : container.getAllSubLevels()) {
            UUID id = body.getUniqueId();
            if (id.equals(craft)) continue;
            var other = system.contact(container, id);
            if (other == null) continue;
            contacts.put(id, other);
            if (!id.equals(ignored)) proximity.check(id, other.center(), other.velocity(), other.radius());
            if (!eclipse && body != sun) {
                var offset = scratch.set(other.center()).sub(self.center());
                double along = offset.dot(light);
                double size = other.radius() / Math.sqrt(3);
                if (along > 0 && along < distance && offset.fma(-along, light).lengthSquared() < size * size)
                    eclipse = true;
            }
        }
        solarFlux = eclipse ? 0 : Celestial.AU * Celestial.AU / (distance * distance);
        for (var rock : system.dormant()) {
            if (!rock.id().equals(ignored)) proximity.check(rock.id(), rock.position(), rock.velocity(), 2.5);
        }
        if (destination != null && !contacts.containsKey(destination)) {
            var other = system.contact(container, destination);
            if (other != null) contacts.put(destination, other);
        }
        var other = contacts.get(destination);
        if (tracking != null) {
            var subject = system.contact(container, tracking);
            if (subject != null) pointing.set(subject.center()).sub(self.center());
            else {
                tracking = null;
                attitude = "level";
            }
        }
        double range = other != null ? other.center().distance(self.center()) : command.distance(self.center());
        if (mission.equals("rendezvous") && other != null) range = Math.max(0, range - other.radius() - self.radius() - 2);
        order = program.update(mission, avoid, attitude, proximity.clearance, proximity.eta,
                destination == null || other != null, range, speed, Math.min(16, StationKeeping.MAX_FORCE / self.mass()));
        mission = order.mode();
        if (other == null) destination = null;
        if (recorder.isEmpty() || sampleTick - recorder.getLast().tick() >= 20) {
            if (recorder.size() == 120) recorder.removeFirst();
            recorder.addLast(new Sample(sampleTick, self.center(), self.velocity(), self.mass(), solarFlux,
                    mission, jets, proximity.threat != null));
        }
    }

    private void stabilize(ServerSubLevel body, PhysicsPipeline pipeline, double dt) {
        if (order.damping() == 0) return;
        var pose = body.logicalPose().orientation();
        desired.zero();
        if (attitude.equals("rate")) pose.transform(desired.set(pointing));
        else if (order.level()) {
            if ((attitude.equals("point") || attitude.equals("track")) && pointing.lengthSquared() > 1e-10) {
                scratch.set(pointing).normalize();
                up.set(0, 1, 0);
                if (Math.abs(scratch.y) > 0.999) up.set(0, 0, 1);
                error.identity().lookAlong(scratch, up).conjugate().mul(scratchRotation.set(pose).conjugate());
            } else {
                pose.transform(up.set(0, 1, 0));
                error.rotationTo(up.x, up.y, up.z, 0, 1, 0);
            }
            desired.set(error.x, error.y, error.z).mul(Math.copySign(4, error.w));
            if (desired.lengthSquared() > 1) desired.normalize();
        }
        desired.sub(pipeline.getAngularVelocity(body, rotation)).mul(Math.min(1, order.damping() * dt));
        if (desired.lengthSquared() > 4 * dt * dt) desired.normalize(2 * dt);
        if (desired.isFinite() && desired.lengthSquared() > 1e-16)
            pipeline.addLinearAndAngularVelocity(body, ZERO, desired);
    }

    void correct(ServerSubLevel body, Vector3d center, double mass, Vector3d impulse,
                 ServerSubLevel host, Celestial type, BeltData.Rock sleeping, PhysicsPipeline pipeline, double dt) {
        jets = 0;
        lastForce.zero();
        if (dt <= 0 || (FragmentPieces.mask(body, Celestial.SATELLITE) & 1) == 0) return;
        stabilize(body, pipeline, dt);
        position.set(center);
        pipeline.getLinearVelocity(body, velocity);
        gravity.set(impulse).div(mass * dt);
        acceleration.set(gravity);
        force.zero();
        switch (order.mode()) {
            case "orbit" -> orbit(host, type, sleeping, pipeline, mass, dt);
            case "burn", "localBurn" -> {
                force.set(command);
                if (order.mode().equals("localBurn")) body.logicalPose().transformNormal(force);
                force.mul(Math.clamp(burnSeconds / dt, 0, 1));
                burnSeconds -= dt;
                if (burnSeconds <= 0) resume();
            }
            case "coast" -> { }
            default -> {
                var other = contacts.get(destination);
                if (other != null) {
                    scratch.set(other.center()).sub(center);
                    velocity.sub(other.velocity());
                } else if (order.mode().equals("velocity")) scratch.set(command);
                else scratch.set(command).sub(center);
                if (!order.mode().equals("velocity") && scratch.lengthSquared() > 1e-12) scratch.normalize(order.speed());
                force.set(scratch).sub(velocity).mul(2).sub(gravity).mul(mass);
            }
        }
        if (order.steer() > 0) {
            scratch.set(proximity.escape).mul(Math.min(mass * 16, StationKeeping.MAX_FORCE));
            force.lerp(scratch, order.steer());
        }
        if (!force.isFinite()) return;
        StationKeeping.limit(force, mass);
        lastForce.set(force);
        impulse.fma(dt, force);
        body.logicalPose().transformNormalInverse(force);
        for (Direction face : NOZZLES) {
            double component = force.x * face.getStepX() + force.y * face.getStepY() + force.z * face.getStepZ();
            if (component < -1e-6) jets |= 1 << face.ordinal();
        }
    }

    private void orbit(ServerSubLevel host, Celestial type, BeltData.Rock sleeping, PhysicsPipeline pipeline,
                       double mass, double dt) {
        if (type == null) return;
        double hostMass;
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
        double mean = StationKeeping.rate(type, hostMass, mass, radius);
        double r = StationKeeping.orbitRadius(radius, eccentricity, phase);
        double rate = StationKeeping.angularRate(mean, radius, eccentricity, r);
        double radial = r * eccentricity * Math.sin(phase) * rate / (1 + eccentricity * Math.cos(phase));
        position.rotateY(node).rotateX(inclination);
        velocity.rotateY(node).rotateX(inclination);
        gravity.rotateY(node).rotateX(inclination);
        StationKeeping.thrust(position, velocity, gravity, mass, r, phase, rate, radial, force);
        force.rotateX(-inclination).rotateY(-node);
        phase = (phase + rate * dt) % Math.TAU;
        setDirty();
    }

    int jets() {
        return jets;
    }
}
