package pandi.railway;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.protocol.ApplyLookType;
import com.hypixel.hytale.protocol.AttachedToType;
import com.hypixel.hytale.protocol.ClientCameraView;
import com.hypixel.hytale.protocol.Direction;
import com.hypixel.hytale.protocol.MouseInputType;
import com.hypixel.hytale.protocol.PositionDistanceOffsetType;
import com.hypixel.hytale.protocol.RotationType;
import com.hypixel.hytale.protocol.ServerCameraSettings;
import com.hypixel.hytale.protocol.packets.camera.SetServerCamera;
import com.hypixel.hytale.server.core.entity.entities.player.CameraManager;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.gamemode.GameModeTypes;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.ArrayDeque;

/** Assist the first-person view on turns and slopes while preserving the native camera elsewhere. */
final class RideCamera {
    static final float SEAT_HEIGHT = 24.5f / 32;
    private static final double PLAYER_MOUNT = 45.0 / 64;
    private final Follow follow = new Follow();
    private boolean overrideView;
    private ClientCameraView sent;
    private double sentYaw, sentPitch;
    private float sentLerp;

    static void align(TransformComponent rider, Train.Pose pose) {
        double downhill = SEAT_HEIGHT * Math.sin(pose.pitch());
        rider.getPosition().set(pose.x() + downhill * Math.sin(pose.yaw()),
                pose.y() + SEAT_HEIGHT * Math.cos(pose.pitch()) - PLAYER_MOUNT,
                pose.z() + downhill * Math.cos(pose.yaw()));
    }

    boolean controlsView() { return sent != null; }

    // V needs a server override only while the native toggle is locked.
    void toggle() {
        overrideView = !overrideView;
    }

    void read(RiderInput input) {
        follow.read(input.yaw(),input.pitch());
    }

    void update(Ref<EntityStore> ref, PlayerRef rider, boolean nativeOutside, boolean rolling,
                double dt, double bodyYaw, double bodyPitch) {
        follow.advance(dt,bodyYaw,bodyPitch);
        boolean outside = nativeOutside != overrideView;
        // No camera packet on boarding, even on a slope. Native third person
        // owns shoulder side, zoom, collision and aim throughout the ride.
        if (outside || !follow.tracking() || (!rolling && sent != ClientCameraView.Custom)) {
            if (!overrideView) {
                clear(ref,rider);
                return;
            }
            var mode = outside ? ClientCameraView.ThirdPerson : ClientCameraView.FirstPerson;
            if (sent != mode) {
                rider.getPacketHandler().writeNoCache(new SetServerCamera(mode,true,null));
                sent = mode;
            }
            return;
        }
        double yaw = follow.yaw(), pitch = follow.pitch();
        float lerp = follow.lerp();
        if (sent == ClientCameraView.Custom && sentLerp == lerp && Math.abs(wrap(yaw-sentYaw)) < .0005
                && Math.abs(pitch-sentPitch) < .0005) return;
        var view = new ServerCameraSettings();
        view.attachedToType = AttachedToType.LocalPlayer;
        view.eyeOffset = true;
        view.applyLookType = ApplyLookType.LocalPlayerLookOrientation;
        view.isFirstPerson = true;
        view.positionDistanceOffsetType = PositionDistanceOffsetType.None;
        view.positionLerpSpeed = 1;
        view.rotationType = RotationType.Custom;
        view.rotation = new Direction((float)yaw,(float)pitch,0);
        view.rotationLerpSpeed = lerp;
        view.mouseInputType = MouseInputType.LookAtTarget;
        view.allowPitchControls = true;
        view.displayReticle = true;
        rider.getPacketHandler().writeNoCache(new SetServerCamera(ClientCameraView.Custom,true,view));
        sent = ClientCameraView.Custom;
        sentLerp = lerp;
        sentYaw = yaw;
        sentPitch = pitch;
    }

    void clear(Ref<EntityStore> ref, PlayerRef rider) {
        if (sent == null) return;
        sent = null;
        var store = ref.getStore();
        var mode = GameModeTypes.getCurrentType(ref,store);
        if (mode != null && mode.getLockedCameraView() != null) {
            rider.getPacketHandler().writeNoCache(new SetServerCamera(mode.getLockedCameraView(),true,null));
            return;
        }
        var manager = store.getComponent(ref,CameraManager.getComponentType());
        if (manager != null) manager.resetCamera(rider);
        else rider.getPacketHandler().writeNoCache(new SetServerCamera(ClientCameraView.Custom,false,null));
    }

    static double wrap(double angle) { return Math.IEEEremainder(angle,2*Math.PI); }

    static final class Follow {
        private final Turn turn = new Turn();
        private final Spring grade = new Spring();
        private double previousYaw = Double.NaN, aim = Double.NaN, elevation;
        private double turnWindow, lookStep;
        private boolean onSlope;

        boolean tracking() {
            return turnWindow > 0 || !turn.steps.isEmpty() || onSlope
                    || Math.abs(grade.value) > .0005 || Math.abs(grade.velocity) > .005;
        }
        double yaw() { return wrap(aim+turn.value); }
        double pitch() { return Math.clamp(elevation+grade.value,-1.51,1.51); }
        float lerp() {
            // Passenger turns the local frame during the bend. While the cart
            // rotates, use the already smoothed world angle directly. Ease back
            // into client interpolation after its last rotation update.
            return (float)(.22+.78*Math.clamp((turnWindow-.02)/.10,0,1));
        }

        // Passenger reports an absolute world-space look direction. In 0.8.3 it
        // ALREADY contains the (interpolated) wagon yaw, but not the slope.
        void read(double headYaw, double headPitch) {
            lookStep = Double.isFinite(aim) ? wrap(headYaw-aim) : 0;
            aim = headYaw;
            elevation = headPitch;
        }

        void advance(double dt, double bodyYaw, double bodyPitch) {
            double seconds = Math.clamp(dt,0,.1);
            onSlope = Math.abs(bodyPitch) > .00001;
            // A bend selects the filter only. Never add its angle to the head.
            // Networked look updates trail the wagon by several ticks.
            if (Double.isFinite(previousYaw) && Math.abs(wrap(bodyYaw-previousYaw)) > .00001)
                turnWindow = .23;
            previousYaw = bodyYaw;
            turn.advance(turnWindow > 0 ? lookStep : 0,seconds);
            lookStep = 0;
            turnWindow -= seconds;
            double forward = Math.cos(aim-bodyYaw);
            grade.approach(.82*Math.atan(Math.tan(bodyPitch)*forward),12,seconds);
        }
    }

    // Spread each piece of the turn over a fixed time with an ease-in and
    // ease-out. The resulting angle is a weighted average of reported head
    // headings. It cannot overshoot either end, even through an S-bend.
    private static final class Turn {
        private record Step(double angle, double start) {}
        private final ArrayDeque<Step> steps = new ArrayDeque<>();
        private double time, value;
        private static final double DURATION = .60;

        void advance(double change, double dt) {
            if (Math.abs(change) > 1e-7) steps.addLast(new Step(change,time));
            time += dt;
            while (!steps.isEmpty() && time-steps.getFirst().start >= DURATION) steps.removeFirst();
            value = 0;
            for (var step : steps) {
                double t = (time-step.start)/DURATION;
                value -= step.angle*(1-t)*(1-t)*(1+2*t);
            }
        }
    }

    /** Exact critically damped step, independent of server tick rate. */
    private static final class Spring {
        double value, velocity;

        void approach(double target, double frequency, double dt) {
            double error = value-target;
            double b = velocity+frequency*error;
            double decay = Math.exp(-frequency*dt);
            value = target+(error+b*dt)*decay;
            velocity = (velocity-frequency*b*dt)*decay;
        }
    }
}
