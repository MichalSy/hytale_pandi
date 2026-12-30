package pandi.railway;

import java.util.ArrayList;
import java.util.Arrays;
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

        // Signed fraction of a tile between the parked end and its cell centre.
        default double contact(Cell from, Cell occupied) { return Double.NaN; }
    }

    static final double STOP_DISTANCE = 1.36;
    private static final double MAX_SPEED = 5;
    private static final double ACCELERATION = 2.5;
    private static final double ROLLING_DRAG = .65;
    private static final double BRAKING = 6;
    private static final double EPS = 1e-8;
    private final List<Cell> path;
    // Distances from the leading edge along the train. A grade is sqrt(2)
    // blocks long. Count a tight turn by its inside clearance to keep the
    // corners of two 23.4-unit rims apart when they meet at right angles.
    private double[] edges;
    private int count;
    private double position;
    private Dir heading;
    private double speed;
    private boolean reverseGear;
    private boolean cruise;
    private Integer choice;
    private State state = State.PAUSED;

    Train(List<Cell> cells, Dir direction, Track.Map map) {
        this(cells,direction,map,cells.size(),0);
    }

    Train(List<Cell> cells, Dir direction, Track.Map map, int cars, double frontOffset) {
        path = new ArrayList<>(cells);
        count = cars;
        measure(map);
        position = edges[1]*(.5+frontOffset);
        heading = cells.size() > 1 ? cells.get(1).towards(cells.getFirst()) : direction;
    }

    private void measure(Track.Map map) {
        edges = new double[path.size()+1];
        for (int i=0;i<path.size();i++)
            edges[i+1] = edges[i] + (bend(i) ? .5 : map.at(path.get(i)).uphill()==null ? 1 : Math.sqrt(2));
    }

    private int index(double distance) {
        int i = Arrays.binarySearch(edges,distance);
        if (i<0) i = -i-2;
        return Math.clamp(i,0,path.size()-1);
    }

    private double fraction(double distance, int i) {
        return (distance-edges[i])/(edges[i+1]-edges[i])-.5;
    }

    State state() { return state; }
    Dir heading() { return heading; }
    Cell front() { return path.get(index(position)); }
    List<Cell> cells() {
        return path.subList(index(position),index(position+count-1)+1);
    }
    double endOffset(boolean first) {
        double end = first ? position : position+count-1;
        return fraction(end,index(end)) * (first ? -1 : 1);
    }
    // At most two carts fit on the same ramp. Identify the exposed end
    // from the approach direction if both occupy this single cell.
    boolean approachesFront(Dir approach) {
        return approach == heading.back();
    }
    void reserve(Set<Cell> cells) { cells.addAll(state == State.RUNNING ? path : cells()); }
    void choose(int turn) { choice = turn; }
    void start() { cruise = true; state = State.RUNNING; }
    void stop() { halt(State.PAUSED); }
    void board() { stop(); reverseGear = false; choice = null; }
    boolean backing() { return reverseGear; }
    double speed() { return speed; }

    // At a standing start, W follows the view from the driver's actual seat.
    // Keep the old axis if the driver is looking directly across the tracks.
    void face(int seat, Track.Map map, double x, double z) {
        if (speed > 0) return;
        double yaw = pose(seat,map).yaw();
        double dot = -Math.sin(yaw)*x-Math.cos(yaw)*z;
        if (Math.abs(dot) > 1e-4) reverseGear = dot < 0;
    }

    void attach(List<Cell> ahead, int addedCars, Track.Map map) {
        // The contacted tile is already at the front of the route. Two carts
        // can share a sloping tile, so car counts need not equal tile counts.
        if (state != State.COUPLED || !path.getFirst().equals(ahead.getLast()))
            throw new IllegalStateException();
        path.addAll(0,ahead.subList(0,ahead.size()-1));
        measure(map);
        position += edges[ahead.size()-1]-addedCars;
        count += addedCars;
        heading = path.get(1).towards(path.getFirst());
        choice = null;
        stop();
    }

    void reverse() {
        Collections.reverse(path);
        double total = edges[path.size()];
        position = total-(position+count-1);
        double[] reversed = new double[edges.length];
        for (int i=0;i<edges.length;i++) reversed[i]=total-edges[path.size()-i];
        edges = reversed;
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

    private void trim(Track.Map map) {
        // Keep one spare rail behind the last wagon to preserve curve tangents.
        int needed = index(position+count-1)+2;
        if (path.size()>needed) {
            path.subList(needed,path.size()).clear();
            measure(map);
        }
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
            double oldPosition = position;
            boolean extended = false, junction = false;
            double limit = 0;
            State stopAtLimit = null;
            // A reversal can put an already planned route cell in front of us.
            // Recheck its occupancy even when no new cell needs to be added.
            boolean contact = path.size()>1 && occupied.contains(path.getFirst());
            if (!contact && position <= edges[1]+EPS) {
                Cell tip = path.getFirst();
                var exits = map.exits(tip);
                exits.remove(heading.back());
                if (exits.isEmpty()) {
                    stopAtLimit = State.END;
                    limit = edges[1]/2;
                } else {
                    Dir preferred = heading.turn(choice == null ? steering : choice);
                    Dir direction = exits.contains(preferred) ? preferred :
                            exits.contains(heading) ? heading : exits.getFirst();
                    Cell candidate = map.neighbor(tip,direction);
                    if (path.contains(candidate)) return halt(State.BLOCKED);
                    contact = occupied.contains(candidate);
                    if (contact && !Double.isFinite(clearance.contact(tip,candidate))) return halt(State.BLOCKED);
                    junction = exits.size()>1;
                    extended = true;
                    double fromEntry = position-edges[1];
                    path.addFirst(candidate);
                    measure(map);
                    // A switch becomes a bend only after choosing the exit.
                    position = edges[2]+fromEntry;
                    heading = direction;
                }
            }
            if (contact) {
                double offset = clearance.contact(path.get(1),path.getFirst());
                if (!Double.isFinite(offset)) return halt(State.BLOCKED);
                limit = edges[1]*(.5+offset)+1;
                stopAtLimit = State.COUPLED;
            }
            if (stopAtLimit != null && position <= limit+EPS) {
                if (contact) position = limit;
                return halt(stopAtLimit);
            }
            double rate = bend(index(position-EPS)) ? 2/Math.PI : 1;
            double target = Math.max(limit,position-Math.min(.05,remaining)*rate);
            if (position>edges[1]+EPS && target<edges[1]) target = edges[1];
            if (!clearance.clear(pose(0,map),sample(target,map))) {
                if (extended) {
                    position = oldPosition;
                    path.removeFirst();
                    measure(map);
                    heading = previous;
                }
                return halt(State.BLOCKED);
            }
            if (junction) choice = null;
            remaining -= (position-target)/rate;
            position = target;
            trim(map);
            if (stopAtLimit != null && position <= limit+EPS) return halt(stopAtLimit);
        }
        return state;
    }

    Pose pose(int index, Track.Map map) { return sample(position+index,map); }

    private Pose sample(double t, Track.Map map) {
        int i = index(t);
        Cell cell = path.get(i);
        Track rail = map.at(cell);
        double offset = -fraction(t,i);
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
