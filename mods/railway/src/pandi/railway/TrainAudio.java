package pandi.railway;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3dc;

/** Rolling and effort sounds follow the train centre. A buffer strike comes from the leading cart. */
final class TrainAudio {
    private final Ref<EntityStore> source;
    private final Playback playback = new Playback();

    TrainAudio(Ref<EntityStore> source) { this.source = source; }

    private void play(Store<EntityStore> store, String name, Vector3dc p, double strength, double pitch) {
        int id = SoundEvent.getAssetMap().getIndexOrDefault("SFX_Pandi_Rail_" + name, 0);
        if (id > 0)
            SoundUtil.playSoundEvent3d(id, SoundCategory.SFX, p.x(),p.y(),p.z(),(float)strength,(float)pitch,store);
    }

    static double rollVolume(double speed) {
        // Fade continuously across the full speed range, including the last metre of coasting.
        return Math.clamp(speed / Train.MAX_SPEED,0.,1.);
    }

    static double impactVolume(Train.State before, Train.State after, double speed) {
        // Check the state before throttle. Holding a pedal against the buffer can briefly
        // re-enter RUNNING within each tick, but those ticks start and finish at END.
        if (before != Train.State.RUNNING || after != Train.State.END || speed < Train.MAX_SPEED / 2)
            return 0;
        double fraction = rollVolume(speed);
        return fraction * fraction;
    }

    void impact(Store<EntityStore> store, Vector3dc front, Train.State before, Train.State after, double speed) {
        double strength = impactVolume(before,after,speed);
        if (strength > 0) play(store,"Impact",front,strength,1);
    }

    void stop() { playback.reset(); }

    void update(Store<EntityStore> store, float dt, double previous, double speed, int pedal) {
        if (!source.isValid()) {
            stop();
            return;
        }
        var p = store.getComponent(source,TransformComponent.getComponentType()).getPosition();
        double pitch = playback.tick(dt,previous,speed,pedal,p.x(),p.y(),p.z());
        if (pitch > 0) play(store,"Roll",p,rollVolume(speed),pitch);
        if (playback.cue == Cue.PULL) play(store,"Pull",p,1 - previous * .12,1);
        if (playback.cue == Cue.BRAKE) play(store,"Brake",p,Math.min(1,.2 + previous * .16),1);
    }

    /**
     * A 160 ms one-shot with 68 ms equal-power fades overlaps the next at 92 ms.
     * Even at the lowest pitch, the last clip ends within 191 ms without a stop packet.
     */
    static final class Playback {
        private final Cues cues = new Cues();
        private double x, y, z, remaining;
        private boolean sampled;
        Cue cue = Cue.NONE;

        void reset() {
            sampled = false;
            remaining = 0;
            cue = cues.last = Cue.NONE;
        }

        /** Return the playback rate for one new clip, or zero when no clip is due. */
        double tick(double dt, double previous, double speed, int pedal, double x, double y, double z) {
            // Fleet applies this tick's transforms after audio. Compare two completed positions.
            double dx = x - this.x, dy = y - this.y, dz = z - this.z;
            boolean moved = sampled && dx*dx + dy*dy + dz*dz > 1e-10;
            this.x = x;
            this.y = y;
            this.z = z;
            sampled = speed > 0;
            cue = cues.tick(dt,previous,moved ? speed : 0,pedal);
            if (remaining > 0) remaining = Math.max(-.04,remaining-Math.min(dt,.15));
            if (!moved || speed <= 0) {
                remaining = Math.max(0,remaining);
                return 0;
            }
            if (remaining > 0) return 0;
            double pitch = .84 + .34 * rollVolume(speed);
            remaining += .092 / pitch;
            return pitch;
        }
    }

    enum Cue { NONE, PULL, BRAKE }

    /** Fire once on a change of effort. Let each sample finish before retriggering it. */
    static final class Cues {
        private Cue last = Cue.NONE;
        private double pullDelay, brakeDelay;

        Cue tick(double dt, double previous, double speed, int pedal) {
            pullDelay -= dt;
            brakeDelay -= dt;
            Cue before = last;
            last = speed <= 0 ? Cue.NONE : speed > previous ? Cue.PULL :
                    speed < previous && pedal != 0 ? Cue.BRAKE : Cue.NONE;
            if (last == before) return Cue.NONE;
            if (last == Cue.PULL && pullDelay <= 0 && previous < 4.5) {
                pullDelay = 1.1;
                return last;
            }
            if (last == Cue.BRAKE && brakeDelay <= 0 && previous > .35) {
                brakeDelay = .75;
                return last;
            }
            return Cue.NONE;
        }
    }
}
