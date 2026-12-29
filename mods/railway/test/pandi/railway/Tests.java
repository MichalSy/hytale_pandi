package pandi.railway;

import java.util.HashMap;
import java.util.List;
import java.util.Set;

import pandi.railway.Track.Cell;
import static pandi.railway.Track.Dir.*;

public class Tests {
    static final Track STRAIGHT = Track.of(null, N, S);
    static final Track SIDE = Track.of(null, E, W);
    static final Cell A = new Cell(0, 0, 3);
    static final Cell B = new Cell(0, 0, 4);
    static final Cell C = new Cell(0, 0, 5);
    static final Cell SLOPE = new Cell(0, 0, 2);
    static final Cell HIGH = new Cell(0, 1, 1);
    static final Cell FORK = new Cell(0, 1, 0);

    static class Layout extends HashMap<Cell, Track> implements Track.Map {
        private static final long serialVersionUID = 1L;
        @Override public Track at(Cell cell) { return get(cell); }
        Layout() {
            put(A, STRAIGHT); put(B, STRAIGHT); put(C, STRAIGHT);
            put(SLOPE, Track.of(N, S, N)); put(HIGH, STRAIGHT);
            put(FORK, Track.of(null, E, S, W));
            for (int i = 1; i <= 4; i++) {
                put(new Cell(i, 1, 0), SIDE);
                put(new Cell(-i, 1, 0), SIDE);
            }
        }
    }

    private static void close(double a, double b) {
        if (Math.abs(a - b) > .000001) throw new AssertionError(a + " != " + b);
    }

    static void route(int turn, boolean preselect) {
        Layout map = new Layout();
        var group = Fleet.couple(B, N, map, Set.of(A, B, C, HIGH));
        assert group.equals(List.of(A, B, C));
        Train train = new Train(group, N);
        if (preselect) train.choose(turn);
        for (int i = 0; i < 50; i++) train.tick(.04, map, 0, Set.of());
        assert train.state() == Train.State.BOARDING;
        train.start();
        double lastY = .1;
        for (int i = 0; i < 120; i++) {
            train.tick(.033, map, preselect ? -turn : turn, Set.of());
            double y = train.pose(0, map).y();
            assert y >= lastY && y - lastY < .17;
            lastY = y;
        }
        assert train.state() == Train.State.END;
        for (int i = 0; i < 3; i++) {
            var p = train.pose(i, map);
            close(p.x(), .5 + turn * (4 - i));
            close(p.y(), 1.1);
            close(p.z(), .5);
        }
        train.reverse();
        for (int i = 0; i < 100; i++) train.tick(.04, map, -turn, Set.of());
        assert train.state() == Train.State.END;
        assert train.front().equals(C);
        close(train.pose(2, map).y(), .1);
    }

    public static void main(String[] args) {
        route(-1, false);
        route(1, false);
        route(-1, true);
        route(1, true);
        Layout map = new Layout();
        assert map.neighbor(SLOPE, N).equals(HIGH);
        assert map.neighbor(HIGH, S).equals(SLOPE);
        assert Fleet.launchDirection(C, map, 0, 1) == N;
        assert Fleet.launchDirection(B, map, 0, 1) == S;
        assert new RiderInput(null, 1, 0).turn(0,-1) == 1;
        assert new RiderInput(null, 0, -1).turn(1,0) == -1;
        assert new RiderInput(null, -.2, -1).turn(0,-1) == 0;
        var train = new Train(List.of(A,B), N);
        train.start();
        train.tick(.05, map, 0, Set.of(SLOPE));
        assert train.state() == Train.State.BLOCKED;
        train.start();
        for (int i = 0; i < 6; i++) train.tick(.1, map, 0, Set.of());
        var lead = train.pose(0,map);
        train.stop();
        train.tick(.1, map, 0, Set.of());
        assert train.pose(0,map).equals(lead);
        train.reverse();
        close(lead.z(), train.pose(1,map).z());
        close(lead.y(), train.pose(1,map).y());
        map.remove(SLOPE);
        assert train.tick(.1, map, 0, Set.of()) == Train.State.BROKEN;
        map.put(SLOPE, SIDE);
        assert map.neighbor(A, N) == null;
        map.put(SLOPE, Track.of(null, S));
        map.put(new Cell(0,0,1), STRAIGHT);
        train = new Train(List.of(A), N);
        train.start();
        for (int i = 0; i < 40; i++) train.tick(.05, map, 0, Set.of());
        assert train.front().equals(SLOPE) && train.state() == Train.State.END;
        System.out.println("Railway tests passed.");
    }
}
