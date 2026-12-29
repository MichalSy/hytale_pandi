package pandi.railway;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import pandi.railway.Track.Cell;
import pandi.railway.Track.Dir;

/**
 * The train advances one shared path, not one simulation per cart. A trailing cart
 * always traverses the same edge as its predecessor, even across a junction.
 */
final class Train {
    enum State { BOARDING, RUNNING, PAUSED, END, BLOCKED, BROKEN }
    record Pose(double x, double y, double z, double yaw, double pitch) {}

    private final List<Cell> path;
    private Cell next;
    private Dir heading;
    private double fraction;
    private double speed;
    private double wait = 3;
    private Integer choice;
    private State state = State.BOARDING;

    Train(List<Cell> cells, Dir direction) {
        path = new ArrayList<>(cells);
        heading = cells.size() > 1 ? cells.get(1).towards(cells.getFirst()) : direction;
    }

    State state() { return state; }
    Dir heading() { return heading; }
    Cell front() { return path.getFirst(); }
    void reserve(Set<Cell> cells) {
        cells.addAll(path);
        if (next != null) cells.add(next);
    }
    void choose(int turn) { choice = turn; }
    void start() { state = State.RUNNING; }
    void stop() { state = State.PAUSED; speed = 0; }
    void reverse() {
        // Reflect both the route and progress, so a moving train doesn't jump a block.
        Collections.reverse(path);
        if (next != null) {
            path.add(next);
            next = path.removeFirst();
            fraction = 1 - fraction;
        }
        heading = path.size() > 1 ? path.get(1).towards(front()) : heading.back();
        choice = null;
        speed = 0;
        start();
    }

    private boolean intact(Track.Map map) {
        if (map.at(front()) == null || next != null && !map.linked(front(), next)) return false;
        for (int i = 1; i < path.size(); ++i)
            if (!map.linked(path.get(i), path.get(i-1))) return false;
        return true;
    }

    private State halt(State reason) {
        speed = 0;
        return state = reason;
    }

    State tick(double dt, Track.Map map, int lookTurn, Set<Cell> occupied) {
        if (!intact(map)) return halt(State.BROKEN);
        if (state == State.BOARDING && (wait -= dt) <= 0) start();
        if (state != State.RUNNING) return state;
        dt = Math.min(dt, .15);
        speed = Math.min(5, speed + 4 * dt);
        while (dt > 0) {
            if (next == null) {
                var exits = map.exits(front());
                exits.remove(heading.back());
                if (exits.isEmpty()) return halt(State.END);
                Dir preferred = heading.turn(choice == null ? lookTurn : choice);
                if (exits.size() > 1) choice = null;
                Dir direction = exits.contains(preferred) ? preferred :
                        exits.contains(heading) ? heading : exits.getFirst();
                Cell candidate = map.neighbor(front(), direction);
                if (occupied.contains(candidate) || path.contains(candidate)) return halt(State.BLOCKED);
                next = candidate;
                heading = direction;
            }
            double seconds = (1 - fraction) / speed;
            if (dt < seconds) {
                fraction += dt * speed;
                break;
            }
            dt -= seconds;
            path.addFirst(next);
            path.removeLast();
            fraction = 0;
            next = null;
        }
        return state;
    }

    Pose pose(int index, Track.Map map) {
        Cell a = path.get(index);
        Cell b = index == 0 ? next : path.get(index - 1);
        Track here = map.at(a);
        Dir d = b == null ? heading : a.towards(b);
        double y = a.y() + here.height();
        double grade = here.uphill() == null ? 0 : (here.uphill() == d ? 1 : -1);
        if (b != null) {
            // The common port is the midpoint. This keeps a flat-to-ramp transition
            // flat until the wheels reach the actual edge of the sloped block.
            double edge = a.y() + here.level(d) + .1;
            double end = b.y() + map.at(b).height();
            grade = 2 * (fraction < .5 ? edge - y : end - edge);
            y = fraction < .5 ? y + fraction * grade : edge + (fraction - .5) * grade;
        }
        return new Pose(a.x() + .5 + d.x * fraction, y, a.z() + .5 + d.z * fraction,
                Math.atan2(-d.x, -d.z), Math.atan(grade));
    }
}
