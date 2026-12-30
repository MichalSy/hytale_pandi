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
        assert train.state() == Train.State.PAUSED;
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
        close(train.pose(2,map).y(), .1);
    }

    static void formation() {
        Layout map = new Layout();
        var train = new Train(List.of(A,B),N);
        close(train.pose(0,map).z(),3.5);
        close(train.pose(1,map).z(),4.5);
        train.start();
        train.choose(1);
        boolean rounded = false;
        for (int i=0; i<220; i++) {
            train.tick(.02,map,0,Set.of());
            var a = train.pose(0,map);
            var b = train.pose(1,map);
            double gap = Math.sqrt(a.distance2(b.x(),b.y(),b.z()));
            assert gap >= .707 && gap <= Math.sqrt(2)+.0001 : gap;
            if (!rounded && a.x()>.51 && a.x()<.99 && a.z()<1) {
                close(Math.hypot(a.x()-1,a.z()-1),.5);
                rounded = true;
                train.reverse();
                close(train.pose(1,map).distance2(a.x(),a.y(),a.z()),0);
                close(train.pose(0,map).distance2(b.x(),b.y(),b.z()),0);
                train.reverse();
            }
        }
        assert rounded;
        assert train.state()==Train.State.END;
    }

    static void manual() {
        var map = new Layout();
        for (int z=0;z<30;z++) map.put(new Cell(0,0,z),STRAIGHT);
        var train = new Train(List.of(new Cell(0,0,20),new Cell(0,0,21)),N);
        var keys = new Controls();
        train.board();
        for (int i=0;i<100;i++) train.tick(.1,map,0,Set.of());
        close(train.pose(0,map).z(),20.5);
        keys.set(Controls.Key.Forward,true);
        for (int i=0;i<20;i++) {
            assert !train.throttle(keys.pedal(),.05);
            train.tick(.05,map,keys.turn(),Set.of());
        }
        close(train.speed(),2.5);
        double start = train.pose(0,map).z();
        assert start < 20.5;
        keys.set(Controls.Key.Forward,false);
        for (int i=0;i<20;i++) {
            train.throttle(keys.pedal(),.05);
            train.tick(.05,map,keys.turn(),Set.of());
        }
        close(train.speed(),1.85);
        close(start-train.pose(0,map).z(),2.5-.65*.525);
        start = train.pose(0,map).z();
        keys.set(Controls.Key.Back,true);
        for (int i=0;i<7;i++) {
            assert !train.throttle(keys.pedal(),.05);
            train.tick(.05,map,keys.turn(),Set.of());
        }
        assert train.speed()==0 && train.pose(0,map).z()<start && !train.backing();
        var last = train.pose(1,map);
        assert train.throttle(keys.pedal(),.05) && train.backing();
        close(train.pose(0,map).z(),last.z());
        train.tick(.05,map,keys.turn(),Set.of());
        assert train.pose(0,map).z()>last.z();
        keys.set(Controls.Key.Back,false);
        train.throttle(keys.pedal(),.1);
        close(train.speed(),.06);
        train.throttle(keys.pedal(),.1);
        assert train.speed()==0 && train.state()==Train.State.PAUSED;
        keys.set(Controls.Key.Left,true);
        assert keys.turn()==-1;
        keys.set(Controls.Key.Right,true);
        assert keys.turn()==0;
        keys.set(Controls.Key.Left,false);
        assert keys.turn()==1;
        keys.set(Controls.Key.Right,false);
        assert keys.turn()==0;
        keys.set(Controls.Key.Forward,true);
        keys.set(Controls.Key.Right,true);
        keys.releasePedals();
        assert keys.pedal()==0 && keys.turn()==1;
    }

    static void coasting(int pedal) {
        Layout map = new Layout();
        for (int z=0;z<100;z++) map.put(new Cell(0,0,z),STRAIGHT);
        var train = new Train(List.of(new Cell(0,0,50)),N);
        for (int i=0;i<60;i++) {
            train.throttle(pedal,.05);
            train.tick(.05,map,0,Set.of());
            close(train.speed(),Math.min((i+1)*.125,5));
        }
        double start = train.pose(0,map).z();
        for (int i=0;i<160;i++) {
            train.throttle(0,.05);
            train.tick(.05,map,0,Set.of());
            close(train.speed(),Math.max(0,5-(i+1)*.0325));
        }
        assert train.state()==Train.State.PAUSED;
        double distance = pedal*(start-train.pose(0,map).z());
        assert distance>19 && distance<19.3 : distance;
    }

    static void docking(int pedal, double offset, int parked) {
        Layout map = new Layout();
        for (int z=0;z<40;z++) map.put(new Cell(0,0,z),STRAIGHT);
        var train = new Train(List.of(new Cell(0,0,20),new Cell(0,0,21)),N);
        Cell near = new Cell(0,0,pedal>0 ? 13 : 28);
        var ahead = parked==1 ? List.of(near) : List.of(near.step(pedal>0 ? N : S,0),near);
        var obstacle = new Train.Clearance() {
            public boolean clear(Train.Pose from,Train.Pose to) { return true; }
            public double contact(Cell from,Cell to) {
                assert to.equals(near) && map.linked(from,to);
                return offset;
            }
        };
        for (int i=0;i<80;i++) {
            train.throttle(i<17 ? pedal : 0,.1);
            train.tick(.1,map,0,Set.copyOf(ahead),obstacle);
            if (train.state()==Train.State.COUPLED) break;
        }
        assert train.state()==Train.State.COUPLED;
        close(train.speed(),0);
        var lead = train.pose(0,map);
        train.attach(ahead);
        close(lead.z(),train.pose(parked,map).z());
        close(train.pose(parked-1,map).z(),near.z()+.5+pedal*offset);
        assert train.state()==Train.State.PAUSED && train.cells().size()==parked+2;
        var tail = train.pose(parked+1,map);
        for (int i=0;i<25;i++) {
            boolean turned = train.throttle(-pedal,.05);
            assert turned==(i==0);
            if (turned) close(train.pose(0,map).z(),tail.z());
            train.tick(.05,map,0,Set.of());
            for (int j=1;j<parked+2;j++)
                close(train.pose(j-1,map).z()-train.pose(j,map).z(),pedal);
        }
        assert pedal*(train.pose(0,map).z()-tail.z())>1;
    }

    static void parkedAfterStop() {
        Track.Map map = cell -> List.of(A,B,C).contains(cell) ? STRAIGHT : null;
        var train = new Train(List.of(B),N);
        train.start();
        for (int i=0;i<60;i++) train.tick(.05,map,0,Set.of());
        assert train.state()==Train.State.END && train.front().equals(A);
        // The rail behind the stopped cart is still present in its route history.
        // Place a new cart there, then start backing up.
        assert train.throttle(-1,.05);
        var obstacle = new Train.Clearance() {
            public boolean clear(Train.Pose from,Train.Pose to) { return true; }
            public double contact(Cell from,Cell to) {
                assert from.equals(A) && to.equals(B);
                return 0;
            }
        };
        assert train.tick(.05,map,0,Set.of(B),obstacle)==Train.State.COUPLED;
        train.attach(List.of(B));
        assert train.cells().equals(List.of(B,A));
        close(train.pose(0,map).z(),4.5);
        close(train.pose(1,map).z(),3.5);
        for (int i=0;i<50;i++) {
            train.throttle(-1,.05);
            train.tick(.05,map,0,Set.of());
        }
        assert train.cells().equals(List.of(C,B)) && train.state()==Train.State.END;
    }

    static void collision() {
        Layout map = new Layout();
        for (int z=0;z<16;z++) map.put(new Cell(0,0,z),STRAIGHT);
        var train = new Train(List.of(new Cell(0,0,11),new Cell(0,0,12)),N);
        train.start();
        // Pass a parked wagon on the parallel line and on an upper deck.
        // Brake even if the obstacle is between cell centres.
        for (int i=0;i<80;i++) {
            train.tick(.15,map,0,Set.of(),(a,b) ->
                    !Train.approaching(a,b,1.5,.1,9.5) &&
                    !Train.approaching(a,b,.5,1.1,7.5) &&
                    !Train.approaching(a,b,.5,.1,3.8));
        }
        assert train.state()==Train.State.BLOCKED;
        double gap = train.pose(0,map).z()-3.8;
        assert gap>=Train.STOP_DISTANCE && gap<Train.STOP_DISTANCE+.051 : gap;
        close(train.pose(1,map).z()-train.pose(0,map).z(),1);
        train.reverse();
        train.tick(.1,map,0,Set.of(),(a,b) -> !Train.approaching(a,b,.5,.1,3.8));
        assert train.state()==Train.State.RUNNING;
    }

    public static void main(String[] args) {
        formation();
        manual();
        parkedAfterStop();
        for (int pedal : List.of(1,-1)) {
            coasting(pedal);
            for (double offset : List.of(-.3,0.,.3))
                for (int parked : List.of(1,2))
                    docking(pedal,offset,parked);
        }
        collision();
        route(-1, false);
        route(1, false);
        route(-1, true);
        route(1, true);
        Layout map = new Layout();
        assert map.neighbor(SLOPE, N).equals(HIGH);
        assert map.neighbor(HIGH, S).equals(SLOPE);
        assert Fleet.launchDirection(C, map, 0, 1) == N;
        assert Fleet.launchDirection(B, map, 0, 1) == S;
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
