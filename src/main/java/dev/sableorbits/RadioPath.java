package dev.sableorbits;

import org.joml.Vector3d;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/** Shortest viable route. Nodes represent distinct satellites, not listening computers. */
final class RadioPath {
    static final int RANGE = 8192;
    static final int MAX_RELAYS = 6;
    record Node(Vector3d position, PowerBus power) {}
    private record Hop(Vector3d position, List<PowerBus> via) {}

    static List<PowerBus> find(Vector3d from, Vector3d to, List<Node> repeaters, double cost,
                               BiPredicate<Vector3d, Vector3d> clear) {
        if (reachable(from, to, clear)) return List.of();
        if (repeaters.isEmpty()) return null;
        var queue = new ArrayDeque<Hop>();
        queue.add(new Hop(from, List.of()));
        boolean[] visited = new boolean[repeaters.size()];
        while (!queue.isEmpty()) {
            Hop current = queue.remove();
            for (int i = 0; i < visited.length; i++) {
                if (visited[i]) continue;
                Node node = repeaters.get(i);
                if (node.power.charge < cost || !reachable(current.position, node.position, clear)) continue;
                visited[i] = true;
                List<PowerBus> route = new ArrayList<>(current.via);
                route.add(node.power);
                if (reachable(node.position, to, clear)) return route;
                if (route.size() < MAX_RELAYS) queue.add(new Hop(node.position, route));
            }
        }
        return null;
    }

    private static boolean reachable(Vector3d a, Vector3d b, BiPredicate<Vector3d, Vector3d> clear) {
        return a.distanceSquared(b) <= RANGE * RANGE && clear.test(a, b);
    }
}
