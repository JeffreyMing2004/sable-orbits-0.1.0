package dev.sableorbits;

import org.joml.Vector3d;

import java.util.SplittableRandom;

/** A virtual ship needs only its route until somebody gets close. */
record FleetRoute(int number, Size size, Celestial primary, double radius, double speed, double phase,
                  double tilt, boolean avoids, int livery) {
    enum Size {
        SCOUT(3, 4, 1, 9),
        COURIER(4, 6, 2, 18),
        FREIGHTER(5, 7, 3, 27);

        final int halfWidth, halfLength, crew, buckets;

        Size(int halfWidth, int halfLength, int crew, int buckets) {
            this.halfWidth = halfWidth;
            this.halfLength = halfLength;
            this.crew = crew;
            this.buckets = buckets;
        }
    }

    private static final Celestial[] PORTS = {Celestial.EARTH, Celestial.MARS, Celestial.SATURN, Celestial.JUPITER,
            Celestial.VENUS, Celestial.MERCURY, Celestial.URANUS, Celestial.NEPTUNE, Celestial.PLUTO};

    static FleetRoute[] plan(long seed) {
        var random = new SplittableRandom(seed ^ 0x435245575f534849L);
        var ships = new FleetRoute[random.nextInt(1, 101)];
        for (int i = 0; i < ships.length; i++) {
            Celestial port = i < PORTS.length ? PORTS[i] : Celestial.SUN;
            double radius = switch (port) {
                case SUN -> 180 + (i - PORTS.length) * 48 + random.nextDouble(12);
                case JUPITER, SATURN -> random.nextDouble(174, 191);
                default -> random.nextDouble(67, 79);
            };
            Size size = Size.values()[i < 3 && ships.length >= 3 ? i : random.nextInt(3)];
            // Avoid duplicate patrol lanes even for adjacent seeds. Cap vertical travel in Space.
            ships[i] = new FleetRoute(i + 1, size, port, radius, random.nextDouble(0.5, 1.3),
                    random.nextDouble(Math.TAU), random.nextDouble(-28, 28) / radius,
                    i == 0 || (i > 1 && random.nextInt(4) != 0), random.nextInt(5));
        }
        return ships;
    }

    Vector3d offset(long tick) {
        double angle = phase + tick * 0.05 * speed / radius;
        return new Vector3d(radius * Math.cos(angle), 0, radius * Math.sin(angle)).rotateX(tilt);
    }

    Vector3d tangent(long tick) {
        double angle = phase + tick * 0.05 * speed / radius;
        return new Vector3d(-speed * Math.sin(angle), 0, speed * Math.cos(angle)).rotateX(tilt);
    }
}
