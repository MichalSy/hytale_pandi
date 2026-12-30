package pandi.railway;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.modules.entity.component.AudioComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

/** One moving sound source per train, independent of car order and rider count. */
final class TrainAudio {
    private final Ref<EntityStore> source;
    private final Cues cues = new Cues();
    private int loop;
    private String band;

    TrainAudio(Ref<EntityStore> source) { this.source = source; }

    private static int sound(String name) {
        return SoundEvent.getAssetMap().getIndexOrDefault("SFX_Pandi_Rail_" + name, 0);
    }

    private void setLoop(Store<EntityStore> store, int next) {
        if (loop == next || !source.isValid()) return;
        var type = AudioComponent.getComponentType();
        var old = store.getComponent(source,type);
        var audio = new AudioComponent();
        if (old != null)
            for (int id : old.getSoundEventIds())
                if (id != loop && id != next) audio.addSound(id);
        if (next > 0) audio.addSound(next);
        // An empty AudioUpdate tells existing listeners to stop the previous loop.
        store.putComponent(source,type,audio);
        loop = next;
    }

    private void play(Store<EntityStore> store, String name, double strength) {
        int id = sound(name);
        if (id <= 0) return;
        var p = store.getComponent(source,TransformComponent.getComponentType()).getPosition();
        SoundUtil.playSoundEvent3d(id, SoundCategory.SFX, p.x(),p.y(),p.z(),(float)strength,1f,store);
    }

    void stop(Store<EntityStore> store) {
        setLoop(store,0);
        band = null;
        cues.last = Cue.NONE;
    }

    void update(Store<EntityStore> store, float dt, double previous, double speed, int pedal) {
        var cue = cues.tick(dt,previous,speed,pedal);
        if (speed <= 0) {
            stop(store);
            return;
        }
        // Downshift a little later so short throttle taps don't restart a loop.
        double low = "Slow".equals(band) ? 1.6 : 1.4;
        double high = "Fast".equals(band) ? 3.4 : 3.6;
        String next = speed < low ? "Slow" : speed < high ? "Medium" : "Fast";
        if (!next.equals(band)) {
            setLoop(store,sound(next));
            band = next;
        }
        if (cue == Cue.PULL) play(store,"Pull",1 - previous * .12);
        if (cue == Cue.BRAKE) play(store,"Brake",Math.min(1,.2 + previous * .16));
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
