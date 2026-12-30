package pandi.railway;

import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import pandi.railway.Track.Cell;
import pandi.railway.TrainAudio.Cue;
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
    static final Track ASCENT = Track.of(N, S, N);
    static final Track.Map HILL = cell -> cell.equals(hill(cell.z())) ? ASCENT : null;

    private static Cell hill(int z) { return new Cell(0, 40-z, z); }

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
        if (!(Math.abs(a - b) <= .000001)) throw new AssertionError(a + " != " + b);
    }

    private static void samePosition(Train.Pose a, Train.Pose b) {
        close(a.x(), b.x());
        close(a.y(), b.y());
        close(a.z(), b.z());
    }

    /** A three-car train crosses -64, -32, 0, 32 and 64 at full speed on a loaded straight. */
    static void longStraight() {
        // The server supplies float seconds. Repeatable deviations sum to zero over six ticks.
        float[] jitter = {0, .004f, -.006f, .002f, .001f, -.001f};
        for (var dir : List.of(N,S,E,W)) for (boolean varied : List.of(false,true)) {
            var start = new Cell(-78*dir.x,248,-78*dir.z);
            Track.Map track = c -> {
                if (c.y() != 248) return null;
                if (dir.x == 0) return c.x() == 0 && Math.abs(c.z()) < 96 ? STRAIGHT : null;
                return c.z() == 0 && Math.abs(c.x()) < 96 ? SIDE : null;
            };
            var train = new Train(List.of(start.step(dir,0),start,start.step(dir.back(),0)),dir,track);
            var rider = new TransformComponent();
            var view = new RideCamera.Follow();
            double yaw = Math.atan2(-dir.x,-dir.z);
            double head = RideCamera.wrap(yaw+.37);
            double distance = 0, speed = 0;
            int crossings = 0, sections = 0;
            for (int tick=0; tick<960; tick++) {
                double dt = 1f/30 + (varied ? jitter[tick%jitter.length] : 0f);
                var previous = train.pose(1,track);
                train.throttle(1,dt);
                var state = train.tick(dt,track,0,Set.of());
                assert state == Train.State.RUNNING && train.heading() == dir;
                speed = Math.min(5,speed + 2.5*dt);
                distance += speed*dt;
                close(train.speed(),speed);
                var p = train.pose(1,track);
                double progress = (p.x()-previous.x())*dir.x + (p.z()-previous.z())*dir.z;
                assert Math.abs(progress - speed*dt) < 1e-8
                        : dir + " tick=" + tick + " dt=" + dt + " progress=" + progress + " expected=" + speed*dt;
                close(p.x(),start.x()+.5+dir.x*distance);
                close(p.y(),248.1);
                close(p.z(),start.z()+.5+dir.z*distance);
                close(RideCamera.wrap(p.yaw()-yaw),0);
                close(p.pitch(),0);
                // A fixed off-axis glance must survive route extension and trimming at every tile.
                view.read(head,-.19);
                view.advance(dt,(float)p.yaw(),(float)p.pitch());
                close(RideCamera.wrap(view.yaw()-head),0);
                close(view.pitch(),-.19);
                RideCamera.align(rider,p);
                var seat = rider.getPosition();
                close(seat.x(),p.x());
                close(seat.y(),248.1 + 24.5/32 - 45./64);
                close(seat.z(),p.z());
                if (speed < 5) continue;
                int from = (int)Math.floor(dir.x == 0 ? previous.z() : previous.x());
                int to = (int)Math.floor(dir.x == 0 ? p.z() : p.x());
                if (from != to) crossings++;
                if (Math.floorDiv(from,32) != Math.floorDiv(to,32)) sections++;
            }
            assert crossings == 150 && sections == 5 : dir + " tiles=" + crossings + " sections=" + sections;
        }
        System.out.println("Steady cart, seat and view across 150 tiles and five section boundaries in all directions.");
    }

    private static void checkHill(Train train, int cars) {
        for (int i=0; i<cars; i++) {
            var p = train.pose(i,HILL);
            close(p.y()+p.z(),41.1);
            close(p.pitch(),train.heading()==N ? Math.PI/4 : -Math.PI/4);
            if (i>0) close(train.pose(i-1,HILL).distance2(p.x(),p.y(),p.z()),1);
        }
    }

    static void hillReversals() {
        var train = new Train(List.of(hill(20),hill(21),hill(22)),N,HILL);
        int reversals = 0;
        for (int pedal : List.of(1,-1,1)) {
            for (int i=0; i<60; i++) {
                var a = train.pose(0,HILL);
                var b = train.pose(1,HILL);
                var c = train.pose(2,HILL);
                double speed = train.speed();
                if (train.throttle(pedal,.05)) {
                    reversals++;
                    close(speed,0);
                    samePosition(train.pose(0,HILL),c);
                    samePosition(train.pose(1,HILL),b);
                    samePosition(train.pose(2,HILL),a);
                }
                train.tick(.05,HILL,0,Set.of());
                checkHill(train,3);
                // The middle car keeps its identity when the order flips.
                double dz = train.pose(1,HILL).z()-b.z();
                close(dz,train.heading().z*train.speed()*.05/Math.sqrt(2));
            }
            assert train.heading()==(pedal>0 ? N : S);
            close(train.speed(),5);
        }
        assert reversals==2;
    }

    static void sameRampTile() {
        var train = new Train(List.of(hill(20)),N,HILL,2,-.35);
        assert train.cells().size()==1;
        checkHill(train,2);
        var a = train.pose(0,HILL);
        var b = train.pose(1,HILL);
        for (int i=0;i<30;i++) {
            boolean changed = train.throttle(-1,.05);
            assert changed == (i==0);
            if (changed) {
                samePosition(train.pose(0,HILL),b);
                samePosition(train.pose(1,HILL),a);
            }
            train.tick(.05,HILL,0,Set.of());
            checkHill(train,2);
        }
    }

    // Separating-axis test for the two square steel rims in a horizontal turn.
    static boolean clearRims(Train.Pose a, Train.Pose b) {
        double half = 11.7/32;
        double delta = a.yaw()-b.yaw();
        double required = half*(1+Math.abs(Math.cos(delta))+Math.abs(Math.sin(delta)));
        for (double axis : new double[]{a.yaw(),b.yaw()}) {
            double dx = a.x()-b.x(), dz = a.z()-b.z();
            if (Math.abs(dx*Math.cos(axis)-dz*Math.sin(axis))>required
                    || Math.abs(dx*Math.sin(axis)+dz*Math.cos(axis))>required) return true;
        }
        return false;
    }

    static void startDirection(Controls.Key key) {
        var train = new Train(List.of(hill(20),hill(21),hill(22)),N,HILL);
        var keys = new Controls();
        train.board();
        for (var look : List.of(S,N)) {
            var expected = key==Controls.Key.Forward ? look : N;
            keys.set(key,true);
            boolean choose = keys.chooseAxis(true);
            assert choose == (look==S || key==Controls.Key.Forward);
            if (choose) train.face(1,HILL,look.x,look.z);
            for (int i=0; i<12; i++) {
                if (i==6) {
                    // A fresh press while rolling must not reset the direction.
                    keys.set(key,false);
                    keys.set(key,true);
                    assert !keys.chooseAxis(false);
                    train.face(1,HILL,look.back().x,look.back().z);
                }
                assert !keys.chooseAxis(true);
                double z = train.pose(1,HILL).z();
                train.throttle(keys.pedal(),.05);
                train.tick(.05,HILL,keys.turn(),Set.of());
                assert train.heading()==expected && expected.z*(train.pose(1,HILL).z()-z)>0;
            }
            keys.set(key,false);
            train.stop();
        }
    }

    static void driverOnBend() {
        // Lead points east, driver in the last wagon faces south along a northbound rail.
        var map = new Layout();
        var train = new Train(List.of(new Cell(1,1,0),FORK,HIGH),E,map);
        train.face(2,map,0,1);
        assert train.backing();
        train.face(2,map,1,0); // Looking across that rail keeps the chosen axis.
        assert train.backing();
        assert train.throttle(1,.05);
        assert train.heading()==S;
    }

    static void hillDocking(boolean fromAbove) {
        // Three stopped cars occupy just two ramp tiles. Approach either end.
        var parked = new Train(List.of(hill(15),hill(16),hill(17)),N,HILL);
        var ahead = fromAbove ? parked.cells().reversed() : parked.cells();
        assert ahead.size()==2;
        var train = new Train(fromAbove ? List.of(hill(8),hill(7)) : List.of(hill(23),hill(24)),
                fromAbove ? S : N,HILL);
        var obstacle = new Train.Clearance() {
            public boolean clear(Train.Pose from,Train.Pose to) { return true; }
            public double contact(Cell from,Cell to) {
                assert to.equals(ahead.getLast()) && HILL.linked(from,to);
                return parked.endOffset(fromAbove);
            }
        };
        for (int i=0; i<100; i++) {
            train.throttle(1,.05);
            if (train.tick(.05,HILL,0,Set.copyOf(ahead),obstacle)!=Train.State.RUNNING) break;
        }
        assert train.state()==Train.State.COUPLED;
        var lead = train.pose(0,HILL);
        var tail = train.pose(1,HILL);
        train.attach(ahead,3,HILL);
        assert train.state()==Train.State.PAUSED;
        close(train.speed(),0);
        for (int i=0; i<3; i++)
            samePosition(train.pose(i,HILL),parked.pose(fromAbove ? 2-i : i,HILL));
        samePosition(train.pose(3,HILL),lead);
        samePosition(train.pose(4,HILL),tail);
        checkHill(train,5);
        for (int i=0; i<40; i++) {
            boolean changed = train.throttle(-1,.05);
            assert changed == (i==0);
            if (changed) samePosition(train.pose(0,HILL),tail);
            train.tick(.05,HILL,0,Set.of());
            checkHill(train,5);
        }
        assert train.state()==Train.State.RUNNING;
    }

    static void route(int turn, boolean changeMind) {
        Layout map = new Layout();
        var group = Fleet.couple(B, N, map, Set.of(A, B, C, HIGH));
        assert group.equals(List.of(A, B, C));
        Train train = new Train(group,N,map);
        var keys = new Controls();
        var left = Controls.Key.Left;
        var right = Controls.Key.Right;
        var selected = turn<0 ? left : right;
        var opposite = turn<0 ? right : left;
        keys.set(changeMind ? opposite : selected,true);
        for (int i = 0; i < 50; i++) train.tick(.04, map, 0, Set.of());
        assert train.state() == Train.State.PAUSED;
        keys.set(Controls.Key.Forward,true);
        double lastY = .1;
        for (int i = 0; i < 120; i++) {
            // Only the key held at the junction determines the route.
            if (changeMind && i==20) {
                keys.set(opposite,false);
                keys.set(selected,true);
            }
            train.throttle(keys.pedal(),.033);
            train.tick(.033, map, keys.turn(), Set.of());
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
        keys.set(Controls.Key.Forward,false);
        keys.set(Controls.Key.Back,true);
        keys.set(selected,false);
        keys.set(opposite,true);
        for (int i = 0; i < 100; i++) {
            train.throttle(keys.pedal(),.04);
            train.tick(.04, map, keys.turn(), Set.of());
        }
        assert train.state() == Train.State.END;
        assert train.front().equals(C);
        close(train.pose(2,map).y(), .1);
    }

    static void formation() {
        Layout map = new Layout();
        var train = new Train(List.of(A,B),N,map);
        close(train.pose(0,map).z(),3.5);
        close(train.pose(1,map).z(),4.5);
        boolean rounded = false;
        for (int i=0; i<220; i++) {
            train.throttle(1,.02);
            train.tick(.02,map,1,Set.of());
            var a = train.pose(0,map);
            var b = train.pose(1,map);
            double gap = Math.sqrt(a.distance2(b.x(),b.y(),b.z()));
            assert gap >= .707 && gap <= Math.sqrt(2)+.0001 : gap;
            if (a.pitch()==0 && b.pitch()==0 && a.y()==b.y())
                assert clearRims(a,b) : a+" "+b;
            if (!rounded && a.x()>.51 && a.x()<.99 && a.z()<1) {
                close(Math.hypot(a.x()-1,a.z()-1),.5);
                rounded = true;
                train.stop();
                train.throttle(-1,.02);
                close(train.pose(1,map).distance2(a.x(),a.y(),a.z()),0);
                close(train.pose(0,map).distance2(b.x(),b.y(),b.z()),0);
                train.stop();
                train.throttle(1,.02);
                samePosition(train.pose(0,map),a);
                samePosition(train.pose(1,map),b);
            }
        }
        assert rounded;
        assert train.state()==Train.State.END;
    }

    static void manual() {
        var map = new Layout();
        for (int z=0;z<30;z++) map.put(new Cell(0,0,z),STRAIGHT);
        var train = new Train(List.of(new Cell(0,0,20),new Cell(0,0,21)),N,map);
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
        var train = new Train(List.of(new Cell(0,0,50)),N,map);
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
        var train = new Train(List.of(new Cell(0,0,20),new Cell(0,0,21)),N,map);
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
        train.attach(ahead,ahead.size(),map);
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
        var train = new Train(List.of(B),N,map);
        for (int i=0;i<60;i++) {
            train.throttle(1,.05);
            train.tick(.05,map,0,Set.of());
        }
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
        train.attach(List.of(B),1,map);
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
        var train = new Train(List.of(new Cell(0,0,11),new Cell(0,0,12)),N,map);
        // Pass a parked wagon on the parallel line and on an upper deck.
        // Brake even if the obstacle is between cell centres.
        for (int i=0;i<80;i++) {
            train.throttle(1,.15);
            train.tick(.15,map,0,Set.of(),(a,b) ->
                    !Train.approaching(a,b,1.5,.1,9.5) &&
                    !Train.approaching(a,b,.5,1.1,7.5) &&
                    !Train.approaching(a,b,.5,.1,3.8));
            if (train.state()!=Train.State.RUNNING) break;
        }
        assert train.state()==Train.State.BLOCKED;
        double gap = train.pose(0,map).z()-3.8;
        assert gap>=Train.STOP_DISTANCE && gap<Train.STOP_DISTANCE+.051 : gap;
        close(train.pose(1,map).z()-train.pose(0,map).z(),1);
        train.throttle(-1,.1);
        train.tick(.1,map,0,Set.of(),(a,b) -> !Train.approaching(a,b,.5,.1,3.8));
        assert train.state()==Train.State.RUNNING;
    }

    static void automaticRails() {
        Cell origin = new Cell(-32,96,-1);
        for (int mask=0; mask<16; mask++) {
            var cells = new HashSet<>(Set.of(origin));
            for (var dir : Track.Dir.values()) if ((mask & (1<<dir.ordinal())) != 0)
                cells.add(origin.step(dir,0));
            assert RailLayout.resolve(origin,cells::contains).equals(new Track(mask,null));
        }
        for (var up : Track.Dir.values()) {
            var first = origin.step(up,1);
            var second = first.step(up,1);
            var third = second.step(up.turn(1),0);
            var cells = new HashSet<>(Set.of(origin,first,second,third));
            Track.Map map = cell -> cells.contains(cell) ? RailLayout.resolve(cell,cells::contains) : null;
            assert map.at(origin).equals(Track.of(up,up));
            assert map.at(first).equals(Track.of(up,up,up.back()));
            assert map.at(second).equals(Track.of(null,up.back(),up.turn(1)));
            assert map.neighbor(first,up.back()).equals(origin);
            assert map.neighbor(second,up.back()).equals(first);
            assert map.neighbor(second,up.turn(1)).equals(third);
            var before = origin.step(up.back(),0);
            cells.add(before);
            assert map.at(origin).equals(Track.of(up,up,up.back()));
            cells.remove(first);
            assert map.at(origin).equals(Track.of(null,up.back()));
            assert map.at(second).equals(Track.of(null,up.turn(1)));
            // A higher track running alongside a complete level line must not divert it.
            cells.add(origin.step(up,0));
            cells.add(origin.step(up.turn(1),1));
            assert map.at(origin).equals(Track.of(null,up,up.back()));
        }
    }

    static void rollingSounds() {
        close(TrainAudio.rollVolume(0),0);
        close(TrainAudio.rollVolume(Train.MAX_SPEED),1);
        for (int speed=1;speed<=50;speed++)
            assert TrainAudio.rollVolume(speed*.1) > TrainAudio.rollVolume((speed-1)*.1);
        double dt = 1.0/30;
        var playback = new TrainAudio.Playback();
        Track.Map track = c -> c.x() == 0 && c.z() >= 0 && c.z() <= 16 ? STRAIGHT : null;
        var train = new Train(List.of(new Cell(0,0,8)),N,track);
        train.board();
        for (int pedal : List.of(1,-1)) {
            double lastPitch = 0;
            int lastTick = 0, pulls = 0, stoppedTicks = 0;
            for (int i=0; i<180; i++) {
                var p = train.pose(0,track);
                double previous = train.speed();
                train.throttle(pedal,dt);
                train.tick(dt,track,0,Set.of());
                double pitch = playback.tick(dt,previous,train.speed(),pedal,p.x(),p.y(),p.z());
                if (train.state() == Train.State.END) {
                    // Keep the pedal held against the buffer well beyond the cue cooldown.
                    assert pitch == 0 && playback.cue == Cue.NONE;
                    stoppedTicks++;
                    continue;
                }
                assert playback.cue != Cue.BRAKE;
                if (playback.cue == Cue.PULL) pulls++;
                if (pitch == 0) continue;
                assert .160 / pitch <= .191;
                if (lastPitch > 0) {
                    assert pitch >= lastPitch;
                    assert Math.abs((i-lastTick)*dt - .092/lastPitch) <= dt + 1e-6;
                }
                lastPitch = pitch;
                lastTick = i;
            }
            close(lastPitch,1.18);
            assert pulls == 1 && stoppedTicks > 45;
        }
        // A stale speed, even with alternating acceleration and brake inputs, cannot play on a frozen cart.
        for (int i=0; i<90; i++) {
            double pitch = playback.tick(dt,i%2 == 0 ? 2 : 4,3,1,7,5,4);
            assert pitch == 0 && playback.cue == Cue.NONE;
        }
        playback.reset();
        close(playback.tick(dt,3,3,0,7,5,4),0);
        assert playback.tick(dt,3,2.9,0,7.1,5,4) > 0 && playback.cue == Cue.NONE;
        close(playback.tick(dt,2.9,2.7,-1,7.2,5,4),0);
        assert playback.cue == Cue.BRAKE;
        close(playback.tick(dt,2.7,0,-1,7.3,5,4),0);
        assert playback.cue == Cue.NONE;
    }

    static void accelerationSounds() {
        for (int direction : List.of(1,-1)) {
            var cues = new TrainAudio.Cues();
            assert cues.tick(.05,0,0,direction) == Cue.NONE; // Holding a pedal against the buffer.
            assert cues.tick(.05,0,.125,direction) == Cue.PULL;
            assert cues.tick(.05,.125,.25,direction) == Cue.NONE;
            assert cues.tick(.05,.25,.2175,0) == Cue.NONE;
            assert cues.tick(.05,.2175,.3425,direction) == Cue.NONE; // No overlapping attack.
            assert cues.tick(2,4.9,5,direction) == Cue.NONE;
            assert cues.tick(.05,5,5,direction) == Cue.NONE;
            assert cues.tick(.05,5,4.9675,0) == Cue.NONE; // Coasting is not braking.
            assert cues.tick(.05,4.9675,4.6675,-direction) == Cue.BRAKE;
            assert cues.tick(.05,4.6675,4.3675,-direction) == Cue.NONE;
            assert cues.tick(.05,4.3675,4.335,0) == Cue.NONE;
            assert cues.tick(.05,4.335,4.035,-direction) == Cue.NONE;
            assert cues.tick(.7,4.035,0,-direction) == Cue.NONE;
            assert cues.tick(.05,0,.125,-direction) == Cue.PULL;
        }
    }

    static void instruments() {
        var neutral = DriveHud.Reading.from(0);
        assert neutral.kmh() == 0 && neutral.needle() == 0;
        assert DriveHud.Reading.from(.001).kmh() == 1;
        assert DriveHud.Reading.from(2.5).kmh() == 9;
        for (int direction : List.of(-1,1)) {
            Train train = new Train(List.of(A),N,new Layout());
            for (int i=0;i<50;i++) train.throttle(direction,.05);
            var previous = DriveHud.Reading.from(direction*train.speed());
            assert previous.kmh() == 18 && previous.needle() == 120;
            boolean betweenNumbers = false;
            for (int i=0;i<160;i++) {
                train.throttle(0,.05);
                var next = DriveHud.Reading.from(train.backing() ? -train.speed() : train.speed());
                assert next.kmh() <= previous.kmh() && next.needle() <= previous.needle();
                assert (train.speed()==0) == (next.kmh()==0);
                int offset = neutral.gripTop() - next.gripTop();
                assert Integer.signum(offset) == (train.speed() > 0 ? direction : 0);
                assert Math.abs(offset) <= 49;
                assert Math.abs(offset) <= Math.abs(neutral.gripTop()-previous.gripTop());
                betweenNumbers |= previous.kmh()==next.kmh() && next.gripTop()!=previous.gripTop();
                previous = next;
            }
            assert previous.equals(neutral) && betweenNumbers;
        }
        for (var before : Train.State.values()) for (var after : Train.State.values()) {
            boolean strike = before == Train.State.RUNNING && after == Train.State.END;
            close(TrainAudio.impactVolume(before,after,5),strike ? 1 : 0);
            close(TrainAudio.impactVolume(before,after,2.5),strike ? .25 : 0);
            close(TrainAudio.impactVolume(before,after,2.49),0);
        }
    }

    public static void main(String[] args) {
        instruments();
        CameraTests.run();
        longStraight();
        rollingSounds();
        accelerationSounds();
        automaticRails();
        InventoryTests.run();
        formation();
        manual();
        hillReversals();
        sameRampTile();
        startDirection(Controls.Key.Forward);
        startDirection(Controls.Key.Back);
        driverOnBend();
        hillDocking(false);
        hillDocking(true);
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
        var train = new Train(List.of(A,B),N,map);
        train.throttle(1,.05);
        train.tick(.05, map, 0, Set.of(SLOPE));
        assert train.state() == Train.State.BLOCKED;
        for (int i = 0; i < 6; i++) {
            train.throttle(1,.1);
            train.tick(.1, map, 0, Set.of());
        }
        var lead = train.pose(0,map);
        train.stop();
        train.tick(.1, map, 0, Set.of());
        assert train.pose(0,map).equals(lead);
        train.throttle(-1,.1);
        close(lead.z(), train.pose(1,map).z());
        close(lead.y(), train.pose(1,map).y());
        map.remove(SLOPE);
        assert train.tick(.1, map, 0, Set.of()) == Train.State.BROKEN;
        close(train.speed(),0);
        map.put(SLOPE, SIDE);
        assert map.neighbor(A, N) == null;
        assert train.tick(.1, map, 0, Set.of()) == Train.State.BROKEN;
        map.put(SLOPE, ASCENT);
        assert train.tick(.1, map, 0, Set.of()) == Train.State.PAUSED;
        samePosition(train.pose(1,map),lead);
        train.throttle(1,.1);
        assert train.tick(.1, map, 0, Set.of()) == Train.State.RUNNING;
        assert train.pose(0,map).z() < lead.z();
        map.put(SLOPE, Track.of(null, S));
        map.put(new Cell(0,0,1), STRAIGHT);
        train = new Train(List.of(A),N,map);
        for (int i = 0; i < 40; i++) {
            train.throttle(1,.05);
            train.tick(.05, map, 0, Set.of());
        }
        assert train.front().equals(SLOPE) && train.state() == Train.State.END;
        System.out.println("Railway tests passed.");
    }
}
