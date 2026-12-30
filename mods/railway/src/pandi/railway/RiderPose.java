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
    private static final String[] FACING = {"", "Reverse"};
    private final Map<Ref<EntityStore>,Seat> seats = new HashMap<>();

    // The 0.8.3 client reports the shared V action, but not its current
    // perspective. Mirror it only to decide whether to assist a turn.
    private final Set<Ref<EntityStore>> nativeOutside = new HashSet<>();

    private static final class Seat {
        final Set<Ref<EntityStore>> viewers = new HashSet<>();
        final RideCamera camera = new RideCamera();
        boolean ready;
        int facing = -1;
    }

    private static void send(Store<EntityStore> store, Ref<EntityStore> viewer, int entity, int facing) {
        if (!viewer.isValid()) return;
        var player = store.getComponent(viewer,PlayerRef.getComponentType());
        if (player != null)
            player.getPacketHandler().writeNoCache(new PlayAnimation(entity, facing < 0 ? null : SET,
                    facing < 0 ? null : "PandiRailKneel"+FACING[facing], AnimationSlot.Action));
    }

    void read(Store<EntityStore> store, RiderInput input) {
        var seat = seats.get(input.rider());
        if (seat == null) {
            var component = store.getComponent(input.rider(),ModelComponent.getComponentType());
            if (component == null || !"Characters/Player.blockymodel".equals(component.getModel().getModel())) return;
            seat = new Seat();
            seats.put(input.rider(),seat);
        } else seat.ready = true; // Allow Passenger to attach before sending the pose.
        seat.camera.read(input);
    }

    void viewPressed(Ref<EntityStore> rider) {
        var seat = seats.get(rider);
        if (seat != null && seat.camera.controlsView()) {
            seat.camera.toggle();
        } else if (!nativeOutside.add(rider)) {
            nativeOutside.remove(rider);
        }
    }

    static int facing(int current, double relative, boolean rolling) {
        // A sideways glance never rotates the seated body. Only turn towards
        // the opposite end while parked and looking clearly along the rails.
        if (rolling && current >= 0) return current;
        double along = Math.cos(relative);
        if (current >= 0 && Math.abs(along) < .55) return current;
        return along < 0 ? 1 : 0;
    }

    void follow(Store<EntityStore> store, RiderInput input, float dt, double yaw, double pitch,
                boolean rolling, double signedSpeed) {
        var rider = input.rider();
        var seat = seats.get(rider);
        if (seat == null || !seat.ready) return;
        var player = store.getComponent(rider,PlayerRef.getComponentType());
        if (player != null) {
            seat.camera.update(rider,player,nativeOutside.contains(rider),rolling,dt,yaw,pitch);
            DriveHud.sync(store,rider,player,signedSpeed);
        }
        var network = store.getComponent(rider,NetworkId.getComponentType());
        if (network == null) return;
        int desired = facing(seat.facing,input.yaw()-yaw,rolling);
        boolean changed = seat.facing != desired;
        if (changed) {
            seat.facing = desired;
            send(store,rider,network.getId(),desired);
        }
        // ActiveAnimationComponent only stores an animation name. Late
        // viewers also need the name of the set that contains the action.
        var visible = store.getComponent(rider,EntityTrackerSystems.Visible.getComponentType());
        if (visible == null) {
            seat.viewers.clear();
            return;
        }
        seat.viewers.retainAll(visible.visibleTo.keySet());
        visible.visibleTo.forEach((viewer,tracker) -> {
            if (!viewer.equals(rider) && tracker.sent.containsKey(rider) && (seat.viewers.add(viewer) || changed))
                send(store,viewer,network.getId(),desired);
        });
    }

    void update(Store<EntityStore> store, Set<Ref<EntityStore>> passengers) {
        nativeOutside.removeIf(rider -> !rider.isValid());
        seats.entrySet().removeIf(entry -> {
            var rider = entry.getKey();
            if (!rider.isValid()) return true;
            if (passengers.contains(rider)) return false;
            var seat = entry.getValue();
            var player = store.getComponent(rider,PlayerRef.getComponentType());
            if (player != null) {
                seat.camera.clear(rider,player);
                DriveHud.hide(store,rider,player);
            }
            var network = store.getComponent(rider,NetworkId.getComponentType());
            if (seat.facing >= 0 && network != null) {
                send(store,rider,network.getId(),-1);
                for (var viewer : seat.viewers) send(store,viewer,network.getId(),-1);
            }
            return true;
        });
    }
}
