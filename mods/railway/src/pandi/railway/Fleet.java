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

        boolean active(java.util.Map<Ref<EntityStore>, RiderInput> riders) {
            boolean driving = false;
            Ref<EntityStore> replacement = null;
            for (var cart : cars) {
                if (!cart.isValid()) return false;
                var input = riders.get(cart);
                if (input == null) continue;
                if (driver.equals(input.rider())) driving = true;
                if (replacement == null) replacement = input.rider();
            }
            if (!driving) driver = replacement;
            return driver != null;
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

    void tick(float dt, Store<EntityStore> store, java.util.Map<Ref<EntityStore>, TransformComponent> carts) {
        var riders = new LinkedHashMap<Ref<EntityStore>, RiderInput>();
        var players = new HashMap<Ref<EntityStore>, RiderInput>();
        for (var ref : carts.keySet()) {
            var input = RiderInput.read(store, ref);
            if (input == null) continue;
            riders.put(ref, input);
            players.put(input.rider(), input);
        }
        notified.retainAll(players.keySet());
        runs.removeIf(run -> !carts.keySet().containsAll(run.cars) || !run.active(riders));
        if (riders.isEmpty()) {
            buffers.update(store);
            return;
        }
        var map = new WorldTrack(store.getExternalData().getWorld().getChunkStore());
        var parked = new HashMap<Cell, Ref<EntityStore>>();
        var coupled = new HashSet<Ref<EntityStore>>();
        for (var run : runs) coupled.addAll(run.cars);
        for (var entry : carts.entrySet()) {
            if (coupled.contains(entry.getKey())) continue;
            Cell cell = map.locate(entry.getValue().getPosition());
            if (cell != null) parked.putIfAbsent(cell, entry.getKey());
        }
        for (var entry : riders.entrySet()) {
            var ref = entry.getKey();
            if (coupled.contains(ref)) continue;
            RiderInput input = entry.getValue();
            Cell here = map.locate(carts.get(ref).getPosition());
            if (here == null || !ref.equals(parked.get(here))) {
                if (notified.add(input.rider())) tell(store, input.rider(), "Stelle den Wagen auf eine freie Schiene.");
                continue;
            }
            Dir direction = launchDirection(here, map, input.lookX(), input.lookZ());
            List<Cell> cells = couple(here, direction, map, parked.keySet());
            List<Ref<EntityStore>> cars = new ArrayList<>();
            for (Cell cell : cells) cars.add(parked.remove(cell));
            coupled.addAll(cars);
            runs.add(new Run(new Train(cells, direction), cars, input.rider()));
        }

        // Reserve both sides of each traversed edge. Two approaching trains must not
        // claim the same cell in a single tick, including on a crossing.
        var occupied = new HashSet<>(parked.keySet());
        for (var run : runs) run.train.reserve(occupied);
        for (var run : runs) {
            var train = run.train;
            RiderInput input = players.get(run.driver);
            if (notified.add(run.driver))
                tell(store, run.driver, "Abfahrt in 3 Sekunden. Zum Abbiegen in die Richtung schauen. /zug für Hilfe.");
            var before = train.state();
            var state = train.tick(dt, map, input.turn(train.heading().x, train.heading().z), occupied);
            train.reserve(occupied);
            if (state != before) {
                String message = switch (state) {
                    case END -> "Gleisende. Zurück mit /zug zurück.";
                    case BLOCKED -> "Gleis besetzt. Weiter mit /zug start.";
                    case BROKEN -> "Gleis unterbrochen. Prüfe die Schienen und nutze /zug start.";
                    default -> null;
                };
                if (message != null) tell(store, run.driver, message);
            }
            if (state == Train.State.BROKEN) continue;
            buffers.approach(map, train.front(), train.heading());
            for (int i = 0; i < run.cars.size(); i++) {
                var car = run.cars.get(i);
                var pose = train.pose(i, map);
                var transform = carts.get(car);
                transform.getPosition().set(pose.x(), pose.y(), pose.z());
                transform.getRotation().set((float)pose.pitch(), (float)pose.yaw(), 0);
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
        for (Dir side : List.of(forward, forward.back())) {
            Cell current = start;
            Dir direction = side;
            while (true) {
                Cell neighbor = map.neighbor(current, direction);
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
