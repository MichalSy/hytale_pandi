package pandi.railway;

import java.util.List;

final class CameraTests {
    static void run() {
        for (int sign : List.of(-1,1)) {
            // Replay the fractional, delayed 0.8.3 yaw sequence captured with the
            // mouse still. An extra wagon rotation would turn this bend into a U-turn.
            double[] wagon = {0,9.55,28.65,47.75,66.85,85.95,90};
            double[] reported = {0,0,0,7.145,24.542,43.778,62.366,81.822,89.14,90};
            for (double offset : List.of(0.,Math.PI*.75)) {
                var view = new RideCamera.Follow();
                double start = sign*offset, previous = 0;
                for (int frame=0;frame<36;frame++) {
                    double curve = Math.toRadians(wagon[Math.min(frame,wagon.length-1)]);
                    double head = Math.toRadians(reported[Math.min(frame,reported.length-1)]);
                    view.read(RideCamera.wrap(start+sign*head),0);
                    view.advance(1./30,RideCamera.wrap(start+sign*curve),0);
                    if (frame == 0 || frame >= 29) assert !view.tracking();
                    if (frame >= 1 && frame < 26) assert view.tracking();
                    double seen = sign*RideCamera.wrap(view.yaw()-start);
                    // The client must lock to the smoothed angle before the
                    // first interpolated head sample arrives, even at zero yaw.
                    if (frame >= 1 && frame <= 8) assert view.lerp() == 1;
                    if (frame >= 14) assert view.lerp() < .3;
                    assert seen >= previous-1e-8 && seen <= head+1e-8;
                    assert seen-previous < Math.toRadians(7.6);
                    if (frame == 6) assert seen > 0 && seen < .2;
                    if (frame == 14) assert seen > .63 && seen < 1;
                    if (frame == 34) assert Math.abs(seen-curve) < .001;
                    previous = seen;
                }
                // A manual look on the straight still responds immediately.
                view.read(RideCamera.wrap(start+sign*1.1),-.2);
                view.advance(1./30,RideCamera.wrap(start+sign*Math.PI/2),0);
                assert Math.abs(RideCamera.wrap(view.yaw()-start)-sign*1.1)<.001;
                assert Math.abs(view.pitch()+.2)<.001;
            }
            // Manual look persists independently of the track gradient.
            for (int fps : List.of(20,30,60)) {
                var view = new RideCamera.Follow();
                double base = -.19;
                view.read(0,base);
                for (int i=0;i<fps;i++) {
                    view.advance(1./fps,0,sign*Math.PI/4);
                    assert view.tracking();
                    view.read(0,base); // Pitch is independent of the slope.
                    if (i == 0) assert sign*(view.pitch()-base) > 0 && sign*(view.pitch()-base) < .18;
                }
                assert Math.abs(view.pitch()-base-sign*.82*Math.PI/4) < .001;
                double rawPitch = base;
                view.read(Math.PI/2,rawPitch);
                for (int i=0;i<fps;i++) view.advance(1./fps,0,sign*Math.PI/4);
                assert Math.abs(view.pitch()-base) < .001;
                view.read(Math.PI,rawPitch);
                for (int i=0;i<fps;i++) view.advance(1./fps,0,sign*Math.PI/4);
                assert Math.abs(view.pitch()-base+sign*.82*Math.PI/4) < .001;
                for (int i=0;i<fps;i++) view.advance(1./fps,0,0);
                assert Math.abs(view.pitch()-base) < .001;
                assert !view.tracking();
            }
        }
        var look = new RideCamera.Follow();
        for (int frame=0;frame<900;frame++) {
            double yaw = RideCamera.wrap(frame*.12);
            look.read(yaw,.3);
            look.advance(1./30,0,0);
            assert !look.tracking();
            assert Math.abs(look.yaw()-yaw) < 1e-6 && Math.abs(look.pitch()-.3) < 1e-6;
        }
        for (int current : List.of(0,1)) {
            for (int sign : List.of(-1,1)) {
                assert RiderPose.facing(current,sign*Math.PI/2,false) == current;
                assert RiderPose.facing(current,sign*Math.PI/4,false) == 0;
                assert RiderPose.facing(current,sign*Math.PI,false) == 1;
                assert RiderPose.facing(current,sign*Math.PI,true) == current;
                assert RiderPose.facing(current,0,true) == current;
            }
        }
        System.out.println("Rider facing, custom camera, free look, turns, slopes and return to level checked.");
    }
}
