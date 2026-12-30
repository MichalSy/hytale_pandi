package pandi.railway;

import com.hypixel.hytale.builtin.mounts.vehicle.MinecartComponent;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
import com.hypixel.hytale.server.core.modules.entity.component.ActiveAnimationComponent;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Give vanilla carts their railway model and drive its wheels from actual travel. */
final class CartWheels {
    private static final String BASE = "Items/PandiRailway/";
    // Entity models use 64 units per block before scaling. The wheel diameter is 8.
    private static final double DIAMETER = 8.0 / 64;
    private static final int STEPS = 24;
    private static final String[] IDS = new String[STEPS];
    private static final Map<String, ModelAsset.AnimationSet> POSES = poses();
    private final Map<Ref<EntityStore>, Phase> phases = new HashMap<>();

    private static final class Phase {
        final Model model;
        boolean ready;
        double turns;
        int shown;

        Phase(Model model) { this.model = model; }
    }

    void retain(Set<Ref<EntityStore>> carts) {
        phases.keySet().retainAll(carts);
    }

    // Called for parked carts too. Reattach after a model reload, once per live model.
    void setup(Store<EntityStore> store, Ref<EntityStore> car) {
        var component = store.getComponent(car, ModelComponent.getComponentType());
        var model = component == null ? null : component.getModel();
        var phase = phases.get(car);
        if (phase != null && phase.model == model) {
            // Give the entity tracker a tick to send the new model before playing a pose.
            phase.ready = true;
            return;
        }
        if (model == null || !"Minecart".equals(model.getModelAssetId()) || model.getScale() <= 0
                || !"Rail_Kart".equals(store.getComponent(car, MinecartComponent.getComponentType()).getSourceItem())) {
            phases.remove(car);
            return;
        }
        var rendered = withWheels(model);
        store.replaceComponent(car, ModelComponent.getComponentType(), new ModelComponent(rendered));
        phases.put(car, new Phase(rendered));
    }

    void roll(Store<EntityStore> store, Ref<EntityStore> car, TransformComponent transform,
              Train.Pose pose, boolean backing) {
        var phase = phases.get(car);
        if (phase == null) return;
        double distance = transform.getPosition().distance(pose.x(), pose.y(), pose.z());
        double turns = distance / (Math.PI * DIAMETER * phase.model.getScale());
        phase.turns += backing ? -turns : turns;
        phase.turns -= Math.floor(phase.turns);
        if (!phase.ready) return;
        int frame = (int)Math.round(phase.turns * STEPS) % STEPS;
        if (phase.shown == frame || store.getComponent(car, NetworkId.getComponentType()) == null) return;
        // Existing viewers receive the change. New viewers need the same pose even when parked.
        var active = store.ensureAndGetComponent(car, ActiveAnimationComponent.getComponentType());
        active.setPlayingAnimation(AnimationSlot.Status, IDS[frame]);
        AnimationUtils.playAnimation(car, AnimationSlot.Status, IDS[frame], store);
        phase.shown = frame;
    }

    private static Map<String, ModelAsset.AnimationSet> poses() {
        // PlayAnimation cannot seek to a time. Blend between fixed angles over one server tick.
        var clips = new HashMap<String, ModelAsset.AnimationSet>();
        for (int i = 0; i < STEPS; i++) {
            String id = IDS[i] = "PandiWheel" + i;
            var clip = new ModelAsset.Animation(id, BASE + "Wheels/" + id + ".blockyanim",
                    1f, 1f / 30, true, 1f, new int[0], null);
            clips.put(id, new ModelAsset.AnimationSet(new ModelAsset.Animation[]{clip}, null));
        }
        return Map.copyOf(clips);
    }

    // Only decorate the live model. Keep the vanilla model ID for the saved entity.
    private static Model withWheels(Model m) {
        var sets = new HashMap<>(m.getAnimationSetMap());
        sets.putAll(POSES);
        return new Model(m.getModelAssetId(), m.getScale(), m.getRandomAttachmentIds(),
                m.getConditionalAttachmentIds(), m.getAttachments(), m.getBoundingBox(),
                BASE + "Cart.blockymodel", BASE + "Cart.png", m.getGradientSet(), m.getGradientId(),
                m.getEyeHeight(), m.getCrouchOffset(), m.getSittingOffset(), m.getSleepingOffset(),
                Map.copyOf(sets), m.getCamera(), m.getLight(), m.getParticles(), m.getTrails(),
                m.getBlockCollisionEffects(), m.getPhysicsValues(), m.getDetailBoxes(),
                m.getPhobia(), m.getPhobiaModelAssetId());
    }
}
