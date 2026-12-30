package pandi.railway;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Resource;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import pandi.railway.Track.Cell;
import pandi.railway.Track.Dir;

import java.util.*;

/** World-local, transient. The game persists the actual carts, never the active driver or throttle. */
final class Fleet implements Resource<EntityStore> {
    private final Map<Ref<EntityStore>,Controls> controls = new HashMap<>();

    void input(Ref<EntityStore> rider, Controls.Key key, boolean pressed) {
        controls.computeIfAbsent(rider,_ -> new Controls()).set(key,pressed);
    }

    private final CartWheels wheels = new CartWheels();
    private final Set<Ref<EntityStore>> known = new HashSet<>();
    private final BufferStops buffers = new BufferStops();
    private final List<Run> runs = new ArrayList<>();
    private final Set<Ref<EntityStore>> notified = new HashSet<>();

    @Override public Fleet clone() { return new Fleet(); }

    private static final class Run {
        final Train train;
        final List<Ref<EntityStore>> cars;
        Ref<EntityStore> driver;

        Run(Train train, List<Ref<EntityStore>> cars, Ref<EntityStore> driver) {
            this.train = train;
            this.cars = cars;
            this.driver = driver;
        }

        boolean departed;

        void passengers(Map<Ref<EntityStore>, RiderInput> riders, Track.Map map) {
            RiderInput first = null;
            int seat = 0;
            for (int i=0; i<cars.size(); i++) {
                RiderInput input = riders.get(cars.get(i));
                if (input == null) continue;
                if (input.rider().equals(driver)) return;
                if (first == null) { first = input; seat = i; }
            }
            if (first == null) {
                driver = null;
                train.stop();
                return;
            }
            if (driver == null) {
                var pose = train.pose(seat,map);
                if (-Math.sin(pose.yaw())*first.lookX()-Math.cos(pose.yaw())*first.lookZ() < 0
                        && (cars.size()>1 || map.neighbor(train.front(),train.heading().back())!=null)) {
                    train.reverse();
                    Collections.reverse(cars);
                }
                train.board();
            }
            driver = first.rider();
        }
    }

    String control(Ref<EntityStore> rider, String action) {
        for (var run : runs) {
            if (!rider.equals(run.driver)) continue;
            var train = run.train;
            return switch (action) {
                case "start" -> { train.start(); yield "Der Zug fährt an."; }
                case "stopp" -> { train.stop(); yield "Zug angehalten. Weiter mit /zug start."; }
                case "zurueck" -> {
                    train.reverse();
                    Collections.reverse(run.cars);
                    yield "Fahrtrichtung gewechselt.";
                }
                case "links", "rechts", "geradeaus" -> {
                    train.choose(action.equals("links") ? -1 : action.equals("rechts") ? 1 : 0);
                    yield "Nächste Weiche: " + action + ".";
                }
                default -> "Hilfe mit /zug";
            };
        }
        return "Nur der Fahrer eines Zuges auf Schienen kann ihn steuern.";
    }

    private static void tell(Store<EntityStore> store, Ref<EntityStore> rider, String text) {
        var player = store.getComponent(rider, PlayerRef.getComponentType());
        if (player != null) player.sendMessage(Message.raw(text));
    }

    /** A stationary train can be approached from either end. Keep the two lists in travel order. */
    private record Dock(Run group, List<Cell> cells, List<Ref<EntityStore>> cars) {}

    private final class Traffic implements Train.Clearance {
        final Run run;
        final Track.Map map;
        final Map<Cell,Ref<EntityStore>> parked;
        final Map<Ref<EntityStore>,TransformComponent> carts;
        final Set<Ref<EntityStore>> atRest;
        Dock dock;

        Traffic(Run run, Track.Map map, Map<Cell,Ref<EntityStore>> parked,
                Map<Ref<EntityStore>,TransformComponent> carts, Set<Ref<EntityStore>> atRest) {
            this.run = run;
            this.map = map;
            this.parked = parked;
            this.carts = carts;
            this.atRest = atRest;
        }

        @Override public boolean clear(Train.Pose from, Train.Pose to) {
            // Stopped carts on rails are protected by their cell reservations. The
            // larger emergency distance must not keep their couplers apart.
            for (var entry : carts.entrySet()) {
                if (atRest.contains(entry.getKey()) || run.cars.contains(entry.getKey())) continue;
                var p = entry.getValue().getPosition();
                if (Train.approaching(from,to,p.x(),p.y(),p.z())) return false;
            }
            return true;
        }

        @Override public double contact(Cell from, Cell cell) {
            if (dock == null || !dock.cells.getLast().equals(cell)) {
                dock = findDock(cell,from.towards(cell));
                if (dock == null) return Double.NaN;
            }
            var transform = carts.get(dock.cars.getLast());
            Dir approach = from.towards(cell);
            if (Integer.bitCount(map.at(cell).ports()) == 4) {
                double yaw = transform.getRotation().yaw();
                Dir facing = Dir.nearest(-Math.sin(yaw),-Math.cos(yaw));
                if (approach != facing && approach != facing.back()) return Double.NaN;
            }
            if (dock.group != null && dock.cars.size() > 1)
                return dock.group.train.endOffset(dock.cars.getLast().equals(dock.group.cars.getFirst()));
            // A driver may have stopped between two rail centres.
            var p = transform.getPosition();
            double offset = (cell.x()+.5-p.x())*approach.x + (cell.z()+.5-p.z())*approach.z;
            return Math.clamp(offset,-.499999,.499999);
        }

        private Dock findDock(Cell cell, Dir approach) {
            var single = parked.get(cell);
            if (single != null) return new Dock(null,List.of(cell),List.of(single));
            for (var other : runs) {
                if (other == run || other.train.state() == Train.State.RUNNING
                        || other.train.state() == Train.State.BROKEN) continue;
                var cells = other.train.cells();
                if (!cells.getFirst().equals(cell) && !cells.getLast().equals(cell)) continue;
                if (!other.train.intact(map)) return null;
                if (cells.getLast().equals(cell) && (cells.size()>1 || !other.train.approachesFront(approach)))
                    return new Dock(other,cells,other.cars);
                return new Dock(other,cells.reversed(),other.cars.reversed());
            }
            return null;
        }

        void couple() {
            if (dock.group == null) parked.remove(dock.cells.getLast());
            else runs.remove(dock.group);
            run.train.attach(dock.cells,dock.cars.size(),map);
            run.cars.addAll(0,dock.cars);
            var keys = controls.get(run.driver);
            if (keys != null) keys.releasePedals();
        }
    }

    void tick(float dt, Store<EntityStore> store, java.util.Map<Ref<EntityStore>, TransformComponent> carts) {
        var riders = new LinkedHashMap<Ref<EntityStore>, RiderInput>();
        var players = new HashMap<Ref<EntityStore>, RiderInput>();
        for (var ref : carts.keySet()) {
            wheels.setup(store,ref);
            var input = RiderInput.read(store, ref);
            if (input == null) continue;
            riders.put(ref, input);
            players.put(input.rider(), input);
        }
        notified.retainAll(players.keySet());
        controls.keySet().retainAll(players.keySet());
        boolean changed = !known.equals(carts.keySet());
        if (changed) {
            known.clear();
            known.addAll(carts.keySet());
            wheels.retain(known);
        }
        // Keep existing formations when riders get off. Re-evaluate newly placed pairs.
        runs.removeIf(run -> !known.containsAll(run.cars) ||
            (changed && run.driver == null && !run.departed));
        if (riders.isEmpty() && !changed && runs.isEmpty()) {
            buffers.update(store);
            return;
        }
        var map = new WorldTrack(store.getExternalData().getWorld().getChunkStore());
        var parked = new HashMap<Cell, Ref<EntityStore>>();
        var onGrade = new HashMap<Cell, Ref<EntityStore>>();
        var coupled = new HashSet<Ref<EntityStore>>();
        for (var run : runs) coupled.addAll(run.cars);
        for (var entry : carts.entrySet()) {
            if (coupled.contains(entry.getKey())) continue;
            Cell cell = map.locate(entry.getValue().getPosition());
            if (cell == null) continue;
            var first = parked.putIfAbsent(cell, entry.getKey());
            // A saved train can have two centres on the same 1.414-block rail.
            if (first != null && map.at(cell).uphill()!=null
                    && carts.get(first).getPosition().distance(entry.getValue().getPosition())>.9)
                onGrade.putIfAbsent(cell,entry.getKey());
        }
        // Recreate parked formations before anyone boards.
        var candidates = new LinkedHashSet<>(riders.keySet());
        if (changed) candidates.addAll(parked.values());
        for (var ref : candidates) {
            if (coupled.contains(ref)) continue;
            RiderInput input = riders.get(ref);
            var transform = carts.get(ref);
            Cell here = map.locate(transform.getPosition());
            if (here == null || (!ref.equals(parked.get(here)) && !ref.equals(onGrade.get(here)))) {
                if (input != null && notified.add(input.rider()))
                    tell(store,input.rider(),"Stelle den Wagen auf eine freie Schiene.");
                continue;
            }
            double yaw = transform.getRotation().yaw();
            Dir direction = input == null ? launchDirection(here,map,-Math.sin(yaw),-Math.cos(yaw))
                : launchDirection(here,map,input.lookX(),input.lookZ());
            List<Cell> cells = couple(here,direction,map,parked.keySet());
            if (input == null && cells.size()==1 && !onGrade.containsKey(here)) continue;
            List<Ref<EntityStore>> cars = new ArrayList<>();
            for (int i=0;i<cells.size();i++) {
                Cell cell = cells.get(i);
                var first = parked.remove(cell);
                var second = onGrade.remove(cell);
                if (second != null) {
                    Dir travel = i>0 ? cell.towards(cells.get(i-1)) :
                            cells.size()>1 ? cells.get(1).towards(cell) : direction;
                    var a = carts.get(first).getPosition();
                    var b = carts.get(second).getPosition();
                    boolean inFront = (a.x()-b.x())*travel.x + (a.z()-b.z())*travel.z > 0;
                    cars.add(inFront ? first : second);
                    cars.add(inFront ? second : first);
                } else cars.add(first);
            }
            coupled.addAll(cars);
            double offset = 0;
            if (cars.size()>cells.size()) {
                var lead = carts.get(cars.getFirst()).getPosition();
                var cell = cells.getFirst();
                var axis = cells.size()>1 ? cells.get(1).towards(cell) : direction;
                offset = (cell.x()+.5-lead.x())*axis.x+(cell.z()+.5-lead.z())*axis.z;
            }
            var train = new Train(cells,direction,map,cars.size(),offset);
            runs.add(new Run(train,cars,input==null ? null : input.rider()));
        }

        var occupied = new HashSet<Cell>();
        var atRest = new HashSet<>(parked.values());
        for (var run : runs) {
            if (run.train.state()!=Train.State.RUNNING && run.train.state()!=Train.State.BROKEN)
                atRest.addAll(run.cars);
        }
        for (var run : List.copyOf(runs)) {
            if (!runs.contains(run)) continue; // Already absorbed by another train this tick.
            var train = run.train;
            if (!train.intact(map)) {
                if (run.driver != null && train.state()!=Train.State.BROKEN)
                    tell(store,run.driver,"Gleis unterbrochen. Prüfe die Schienen und nutze /zug start.");
                train.broken();
                continue;
            }
            run.passengers(riders,map);
            RiderInput input = players.get(run.driver);
            if (input != null && notified.add(run.driver))
                tell(store,run.driver,"W beschleunigen · Loslassen zum Ausrollen · S bremsen und rückwärts · A/D an Weichen halten · /zug für Hilfe");
            var before = train.state();
            Controls keys = controls.get(run.driver);
            int turn = keys == null ? 0 : keys.turn();
            if (input != null && keys != null && keys.takeStart() && train.speed() == 0) {
                for (int i=0; i<run.cars.size(); i++) {
                    if (riders.get(run.cars.get(i)) == input) {
                        train.face(i,map,input.lookX(),input.lookZ());
                        break;
                    }
                }
            }
            if (train.throttle(keys == null ? 0 : keys.pedal(),dt))
                Collections.reverse(run.cars);
            // Reserve both sides of moving trains' edges, excluding this train's
            // own route. A rail in its history can now contain a parked cart.
            if (train.state() == Train.State.RUNNING) {
                occupied.clear();
                occupied.addAll(parked.keySet());
                for (var other : runs) if (other != run) other.train.reserve(occupied);
            }
            var traffic = new Traffic(run,map,parked,carts,atRest);
            var state = train.tick(dt,map,turn,occupied,traffic);
            if (state == Train.State.COUPLED) traffic.couple();
            if (state == Train.State.RUNNING) atRest.removeAll(run.cars);
            else atRest.addAll(run.cars);
            run.departed |= state == Train.State.RUNNING || state == Train.State.BLOCKED
                    || state == Train.State.END || state == Train.State.COUPLED;
            if (state != before && input != null) {
                String message = switch (state) {
                    case END -> "Gleisende. Mit der Gegentaste zurückfahren.";
                    case COUPLED -> "Angekuppelt. Zum Weiterfahren W oder S erneut drücken.";
                    case BLOCKED -> "Gleis besetzt. Zum Zurückfahren die Gegentaste halten.";
                    case BROKEN -> "Gleis unterbrochen. Prüfe die Schienen und nutze /zug start.";
                    default -> null;
                };
                if (message != null) tell(store, run.driver, message);
            }
            if (state == Train.State.BROKEN) continue;
            if (input != null) buffers.approach(map, train.front(), train.heading());
            for (int i = 0; i < run.cars.size(); i++) {
                var car = run.cars.get(i);
                var pose = train.pose(i, map);
                var transform = carts.get(car);
                wheels.roll(store,car,transform,pose,train.backing());
                transform.getPosition().set(pose.x(), pose.y(), pose.z());
                // Keep the cart and the camera facing the same way when backing up.
                double pitch = train.backing() ? -pose.pitch() : pose.pitch();
                double yaw = train.backing() ? Math.atan2(-Math.sin(pose.yaw()),-Math.cos(pose.yaw())) : pose.yaw();
                transform.getRotation().set((float)pitch,(float)yaw,0);
                var rider = riders.get(car);
                if (rider == null) continue;
                var passenger = store.getComponent(rider.rider(), TransformComponent.getComponentType());
                if (passenger != null) passenger.setPosition(transform.getPosition());
            }
        }
        buffers.update(store);
    }

    static Dir launchDirection(Cell cell, Track.Map map, double x, double z) {
        return map.exits(cell).stream().max(Comparator.comparingDouble(d -> d.x*x + d.z*z))
                .orElse(Dir.nearest(x, z));
    }

    static List<Cell> couple(Cell start, Dir forward, Track.Map map, Set<Cell> parked) {
        List<Cell> cars = new ArrayList<>();
        cars.add(start);
        for (Dir side : List.of(forward,forward.back())) {
            Cell current = start;
            Dir direction = side;
            while (true) {
                Cell neighbor = map.neighbor(current,direction);
                if (neighbor == null || !parked.contains(neighbor) || cars.contains(neighbor)) break;
                if (side == forward) cars.addFirst(neighbor);
                else cars.addLast(neighbor);
                current = neighbor;
                var exits = map.exits(current);
                exits.remove(direction.back());
                if (exits.size() == 1) direction = exits.getFirst();
            }
        }
        return cars;
    }
}
