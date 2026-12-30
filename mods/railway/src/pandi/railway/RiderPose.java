package pandi.railway;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.packets.entities.PlayAnimation;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
import com.hypixel.hytale.server.core.modules.entity.component.ActiveAnimationComponent;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** A lower-body overlay for human cart passengers. No changes to skin, equipment or global animations. */
final class RiderPose {
    private static final String ID = "PandiRailKneel";
    private static final AnimationSlot SLOT = AnimationSlot.Status;
    private static final Map<String, ModelAsset.AnimationSet> ANIMATIONS = Map.of(ID,
            new ModelAsset.AnimationSet(new ModelAsset.Animation[]{
                    new ModelAsset.Animation(ID,"Characters/Animations/PandiRailway/Kneel.blockyanim",
                            1f,.1f,true,1f,new int[0],null)},null));
    private final Map<Ref<EntityStore>,Seat> seats = new HashMap<>();

    private static final class Seat {
        final Model original;
        final Model seated;
        String previous;
        boolean playing;

        Seat(Model original) {
            this.original = original;
            seated = RailwayModels.withAnimations(original,original.getModel(),original.getTexture(),ANIMATIONS);
        }
    }

    private static void send(Store<EntityStore> store, Ref<EntityStore> rider, String id) {
        var network = store.getComponent(rider,NetworkId.getComponentType());
        if (network == null) return;
        // Broadcast to other viewers only. The driver's own avatar is not
        // guaranteed to be in its viewer's currently visible entity set.
        if (id == null) AnimationUtils.stopAnimation(rider,SLOT,false,store);
        else AnimationUtils.playAnimation(rider,SLOT,id,false,store);
        var player = store.getComponent(rider,PlayerRef.getComponentType());
        if (player != null)
            player.getPacketHandler().writeNoCache(new PlayAnimation(network.getId(),null,id,SLOT));
    }

    void update(Store<EntityStore> store, Set<Ref<EntityStore>> passengers) {
        seats.entrySet().removeIf(entry -> {
            var rider = entry.getKey();
            if (!rider.isValid()) return true;
            var seat = entry.getValue();
            var model = store.getComponent(rider,ModelComponent.getComponentType());
            boolean unchanged = model != null && model.getModel() == seat.seated;
            if (unchanged && passengers.contains(rider)) return false;
            var active = store.getComponent(rider,ActiveAnimationComponent.getComponentType());
            if (seat.playing && active != null && ID.equals(active.getActiveAnimations()[SLOT.ordinal()])) {
                String restore = unchanged ? seat.previous : null;
                active.setPlayingAnimation(SLOT,restore);
                send(store,rider,restore);
            }
            // A skin or model change during a ride takes precedence over the old model.
            if (unchanged) store.replaceComponent(rider,ModelComponent.getComponentType(),new ModelComponent(seat.original));
            return true;
        });

        for (var rider : passengers) {
            var seat = seats.get(rider);
            if (seat == null) {
                var component = store.getComponent(rider,ModelComponent.getComponentType());
                if (component == null || !"Characters/Player.blockymodel".equals(component.getModel().getModel())) continue;
                seat = new Seat(component.getModel());
                seats.put(rider,seat);
                store.replaceComponent(rider,ModelComponent.getComponentType(),new ModelComponent(seat.seated));
                continue; // Send the model to the client before starting its new animation.
            }
            if (seat.playing || store.getComponent(rider,NetworkId.getComponentType()) == null) continue;
            var active = store.ensureAndGetComponent(rider,ActiveAnimationComponent.getComponentType());
            seat.previous = active.getActiveAnimations()[SLOT.ordinal()];
            active.setPlayingAnimation(SLOT,ID);
            send(store,rider,ID);
            seat.playing = true;
        }
    }
}
