package pandi.railway;

import com.hypixel.hytale.builtin.mounts.MountedByComponent;
import com.hypixel.hytale.builtin.mounts.MountedComponent;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

/** Head yaw chooses the forward end at a standing start. Steering comes from held keys. */
record RiderInput(Ref<EntityStore> rider, double yaw, double pitch) {
    double lookX() { return -Math.sin(yaw); }
    double lookZ() { return -Math.cos(yaw); }

    static RiderInput read(ComponentAccessor<EntityStore> store, Ref<EntityStore> cart) {
        var seats = store.getComponent(cart, MountedByComponent.getComponentType());
        if (seats == null) return null;
        for (var rider : seats.getPassengers()) {
            if (!rider.isValid()) continue;
            var mount = store.getComponent(rider, MountedComponent.getComponentType());
            if (mount == null || mount.getSeatIndex() != MountedComponent.DRIVER_SEAT_INDEX
                    || !cart.equals(mount.getMountedToEntity())
                    || store.getComponent(rider, PlayerRef.getComponentType()) == null) continue;

            var head = store.getComponent(rider, HeadRotation.getComponentType());
            if (head == null) continue;
            double yaw = head.getRotation().yaw();
            double pitch = head.getRotation().pitch();
            if (Double.isFinite(yaw) && Double.isFinite(pitch)) return new RiderInput(rider,yaw,pitch);
        }
        return null;
    }
}
