package pandi.railway;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.packets.entities.PlayAnimation;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.EntityTrackerSystems;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** A named action set resolves independently of the player's model and cosmetics. */
final class RiderPose {
    private static final String SET = "PandiRailway";
    private static final String ID = "PandiRailKneel";
    private final Map<Ref<EntityStore>,Seat> seats = new HashMap<>();

    private static final class Seat {
        final Set<Ref<EntityStore>> viewers = new HashSet<>();
        boolean playing;
    }

    private static void send(Store<EntityStore> store, Ref<EntityStore> viewer, int entity, boolean start) {
        if (!viewer.isValid()) return;
        var player = store.getComponent(viewer,PlayerRef.getComponentType());
        if (player != null)
            player.getPacketHandler().writeNoCache(new PlayAnimation(entity,
                    start ? SET : null, start ? ID : null, AnimationSlot.Action));
    }

    void update(Store<EntityStore> store, Set<Ref<EntityStore>> passengers) {
        seats.entrySet().removeIf(entry -> {
            var rider = entry.getKey();
            if (!rider.isValid()) return true;
            if (passengers.contains(rider)) return false;
            var seat = entry.getValue();
            var player = store.getComponent(rider,PlayerRef.getComponentType());
            if (seat.playing && player != null) RideCamera.exit(rider,player);
            var network = store.getComponent(rider,NetworkId.getComponentType());
            if (seat.playing && network != null) {
                send(store,rider,network.getId(),false);
                for (var viewer : seat.viewers) send(store,viewer,network.getId(),false);
            }
            return true;
        });

        for (var rider : passengers) {
            var seat = seats.get(rider);
            if (seat == null) {
                var component = store.getComponent(rider,ModelComponent.getComponentType());
                if (component == null || !"Characters/Player.blockymodel".equals(component.getModel().getModel())) continue;
                seats.put(rider,new Seat());
                continue; // Wait for the native Passenger attachment before applying the pose.
            }
            var network = store.getComponent(rider,NetworkId.getComponentType());
            if (network == null) continue;
            if (!seat.playing) {
                var player = store.getComponent(rider,PlayerRef.getComponentType());
                if (player == null) continue;
                RideCamera.enter(player);
                send(store,rider,network.getId(),true);
                seat.playing = true;
            }
            // ActiveAnimationComponent only stores an animation name. Late
            // viewers also need the name of the set that contains the action.
            var visible = store.getComponent(rider,EntityTrackerSystems.Visible.getComponentType());
            if (visible == null) {
                seat.viewers.clear();
                continue;
            }
            seat.viewers.retainAll(visible.visibleTo.keySet());
            visible.visibleTo.forEach((viewer,tracker) -> {
                if (!viewer.equals(rider) && tracker.sent.containsKey(rider) && seat.viewers.add(viewer))
                    send(store,viewer,network.getId(),true);
            });
        }
    }
}
