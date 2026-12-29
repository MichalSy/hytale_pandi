package pandi.railway;

import com.hypixel.hytale.builtin.mounts.MountedByComponent;
import com.hypixel.hytale.builtin.mounts.MountedComponent;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

/** Steering uses the player's head yaw, independent of the cart's body rotation. */
record RiderInput(Ref<EntityStore> rider, double lookX, double lookZ) {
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
            if (Double.isFinite(yaw)) return new RiderInput(rider, -Math.sin(yaw), -Math.cos(yaw));
        }
        return null;
    }

    /** Relative to travel: -1 left, 0 straight, +1 right. Looking back alone never turns. */
    int turn(int dx, int dz) {
        double lateral = dx * lookZ - dz * lookX;
        double threshold = 0.5 * Math.hypot(dx, dz); // sin(30 degrees)
        if (Math.abs(lateral) < threshold) return 0;
        return (int) Math.signum(lateral);
    }
}
