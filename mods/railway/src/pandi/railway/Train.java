package pandi.railway;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import pandi.railway.Track.Cell;
import pandi.railway.Track.Dir;

/** A single route in front-to-back order. Car positions are sampled along its length. */
final class Train {
    enum State { RUNNING, PAUSED, END, BLOCKED, COUPLED, BROKEN }
    record Pose(double x, double y, double z, double yaw, double pitch) {
        double distance2(double x2, double y2, double z2) {
            double dx = x-x2, dy = y-y2, dz = z-z2;
            return dx*dx + dy*dy + dz*dz;
        }
    }

    interface Clearance {
        boolean clear(Pose from, Pose to);

        // Signed distance from the cell centre where both couplers meet.
        default double contact(Cell from, Cell occupied) { return Double.NaN; }
    }

    static final double STOP_DISTANCE = 1.36;
    private static final double MAX_SPEED = 5;
    private static final double ACCELERATION = 2.5;
    private static final double ROLLING_DRAG = .65;
    private static final double BRAKING = 6;
    private static final double EPS = 1e-8;
    private final List<Cell> path;
    // Integer coordinates are tile centres. Each follower occupies the same
    // point of the previous tile, just like placing carts on consecutive rails.
    private int count;
    private double position;
    private Dir heading;
    private double speed;
    private boolean reverseGear;
    private boolean cruise;
    private Integer choice;
    private State state = State.PAUSED;

    Train(List<Cell> cells, Dir direction) {
        path = new ArrayList<>(cells);
        count = cells.size();
        heading = count > 1 ? cells.get(1).towards(cells.getFirst()) : direction;
    }

    State state() { return state; }
    Dir heading() { return heading; }
    Cell front() { return path.get((int)Math.round(position)); }
    List<Cell> cells() {
        int first = (int)Math.round(position);
        return path.subList(first,first+count);
    }
    void reserve(Set<Cell> cells) { cells.addAll(state == State.RUNNING ? path : cells()); }
    void choose(int turn) { choice = turn; }
    void start() { cruise = true; state = State.RUNNING; }
    void stop() { halt(State.PAUSED); }
    void board() { stop(); reverseGear = false; choice = null; }
    boolean backing() { return reverseGear; }
    double speed() { return speed; }

    // At contact, the original lead car is one rail behind the parked end.
    // Keep the fractional position and the existing driver's forward direction.
    void attach(List<Cell> ahead) {
        if (state != State.COUPLED || ahead.isEmpty()) throw new IllegalStateException();
        if (path.getFirst().equals(ahead.getLast())) {
            path.removeFirst();
            position--;
        }
        path.addAll(0,ahead);
        count += ahead.size();
        heading = path.get(1).towards(path.getFirst());
        choice = null;
        stop();
    }

    void reverse() {
        Collections.reverse(path);
        position = path.size()-count-position;
        heading = path.size()>1 ? path.get(1).towards(path.getFirst()) : heading.back();
        choice = null;
        reverseGear = !reverseGear;
        speed = 0;
        start();
    }

    /** Brake to zero before exchanging the two ends of the train. */
    boolean throttle(int pedal, double dt) {
        dt = Math.min(dt,.15);
        if (pedal == 0) {
            if (state == State.RUNNING && !cruise) {
                speed = Math.max(0,speed-ROLLING_DRAG*dt);
                if (speed == 0) stop();
            }
            return false;
        }
        boolean change = (pedal < 0) != reverseGear;
        if (change && speed > 0) {
            cruise = false;
            speed = Math.max(0,speed-BRAKING*dt);
            if (speed == 0) stop();
            return false;
        }
        if (change) reverse();
        cruise = false;
        state = State.RUNNING;
        speed = Math.min(MAX_SPEED,speed + ACCELERATION*dt);
        return change;
    }

    static boolean approaching(Pose from, Pose to, double x, double y, double z) {
        double distance2 = to.distance2(x,y,z);
        if (distance2 >= STOP_DISTANCE*STOP_DISTANCE || distance2 >= from.distance2(x,y,z)) return false;
        // A cart on a parallel track, or on an overpass, is not in this lane.
        double dx = to.x-from.x, dz = to.z-from.z;
        double cross = dx*(z-to.z)-dz*(x-to.x);
        if (Math.abs(cross) >= .94*Math.hypot(dx,dz)) return false;
        return Math.abs(to.y-from.y)>EPS || Math.abs(y-to.y)<.94;
    }

    void broken() { halt(State.BROKEN); }

    boolean intact(Track.Map map) {
        if (map.at(path.getFirst()) == null) return false;
        for (int i=1; i<path.size(); i++)
            if (!map.linked(path.get(i),path.get(i-1))) return false;
        return true;
    }

    private State halt(State reason) {
        speed = 0;
        cruise = false;
        return state = reason;
    }

    private boolean bend(int i) {
        return i > 0 && i+1 < path.size()
            && path.get(i+1).towards(path.get(i)) != path.get(i).towards(path.get(i-1));
    }

    private void trim() {
        while (position >= 1.5-EPS) {
            path.removeFirst();
            position--;
        }
        while (path.size()-count-position >= 1.5-EPS) path.removeLast();
    }

    State tick(double dt, Track.Map map, int turn, Set<Cell> occupied) {
        return tick(dt,map,turn,occupied,(_,_) -> true);
    }

    State tick(double dt, Track.Map map, int steering, Set<Cell> occupied, Clearance clearance) {
        if (!intact(map)) return halt(State.BROKEN);
        if (state != State.RUNNING) return state;
        dt = Math.min(dt,.15);
        if (cruise) speed = Math.min(MAX_SPEED,speed + ACCELERATION*dt);
        double remaining = speed*dt;
        while (remaining > EPS) {
            Dir previous = heading;
            boolean extended = false, junction = false;
            double limit = 0;
            State stopAtLimit = null;
            // Pick an exit on entry to the tile. The entire train follows
            // the same arc after the steering key has been released.
            if (position > .5+EPS && occupied.contains(path.getFirst())) {
                // After a reversal the last traversed rail is already in our
                // route. Someone may have parked on it since we left it.
                limit = 1 + clearance.contact(path.get(1),path.getFirst());
                if (!Double.isFinite(limit)) return halt(State.BLOCKED);
                stopAtLimit = State.COUPLED;
            } else if (position <= .5+EPS) {
                Cell tip = path.getFirst();
                var exits = map.exits(tip);
                exits.remove(heading.back());
                if (exits.isEmpty()) {
                    stopAtLimit = State.END;
                } else {
                    Dir preferred = heading.turn(choice == null ? steering : choice);
                    Dir direction = exits.contains(preferred) ? preferred :
                            exits.contains(heading) ? heading : exits.getFirst();
                    Cell candidate = map.neighbor(tip,direction);
                    if (path.contains(candidate)) return halt(State.BLOCKED);
                    if (occupied.contains(candidate)) {
                        limit = clearance.contact(tip,candidate);
                        if (!Double.isFinite(limit)) return halt(State.BLOCKED);
                        stopAtLimit = State.COUPLED;
                    } else {
                        junction = exits.size()>1;
                        extended = true;
                        path.addFirst(candidate);
                        position++;
                        heading = direction;
                    }
                }
            }
            if (stopAtLimit != null && position <= limit+EPS) return halt(stopAtLimit);
            double step = Math.min(.05,remaining);
            double target = Math.max(limit,position-step);
            if (position>.5+EPS && target<.5) target = .5;
            if (!clearance.clear(pose(0,map),sample(target,map))) {
                if (extended) {
                    path.removeFirst();
                    position--;
                    heading = previous;
                }
                return halt(State.BLOCKED);
            }
            if (junction) choice = null;
            remaining -= position-target;
            position = target;
            trim();
            if (stopAtLimit != null && position <= limit+EPS) return halt(stopAtLimit);
        }
        return state;
    }

    Pose pose(int index, Track.Map map) { return sample(position+index,map); }

    private Pose sample(double t, Track.Map map) {
        int i = (int)Math.round(t);
        Cell cell = path.get(i);
        Track rail = map.at(cell);
        double offset = i-t;
        Dir incoming = i+1<path.size() ? path.get(i+1).towards(cell) : i>0 ? cell.towards(path.get(i-1)) : heading;
        double x = cell.x()+.5, y = cell.y()+rail.height(), z = cell.z()+.5;
        if (bend(i)) {
            Dir exit = cell.towards(path.get(i-1));
            double theta = (offset+.5)*Math.PI/2;
            double s = Math.sin(theta), c = Math.cos(theta);
            x += .5*((s-1)*incoming.x+(1-c)*exit.x);
            z += .5*((s-1)*incoming.z+(1-c)*exit.z);
            return new Pose(x,y,z,Math.atan2(-incoming.x*c-exit.x*s,-incoming.z*c-exit.z*s),0);
        }
        double grade = rail.uphill()==null ? 0 : rail.uphill()==incoming ? 1 : -1;
        return new Pose(x+offset*incoming.x,y+offset*grade,z+offset*incoming.z,
                Math.atan2(-incoming.x,-incoming.z),Math.atan(grade));
    }
}
