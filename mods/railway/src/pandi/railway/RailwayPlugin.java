package pandi.railway;

import com.hypixel.hytale.builtin.mounts.MountSystems;
import com.hypixel.hytale.builtin.mounts.MountedComponent;
import com.hypixel.hytale.builtin.mounts.vehicle.MinecartComponent;
import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.SystemDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.RefChangeSystem;
import com.hypixel.hytale.component.system.tick.TickingSystem;
import com.hypixel.hytale.protocol.MovementControllerType;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.Set;

public final class RailwayPlugin extends JavaPlugin {
    public RailwayPlugin(JavaPluginInit init) { super(init); }

    @Override protected void setup() {
        var registry = getEntityStoreRegistry();
        var fleets = registry.registerResource(Fleet.class, Fleet::new);
        registry.registerSystem(new SeatSystem());
        registry.registerSystem(new DriveSystem(fleets));
        getCommandRegistry().registerCommand(new TrainCommand((rider, action) ->
                rider.getStore().getResource(fleets).control(rider, action)));
    }

    // Passenger mode retains the native attachment, view and dismount control.
    // The client must not drive the cart independently of the rest of the train.
    static final class SeatSystem extends RefChangeSystem<EntityStore, MountedComponent> {
        @Override public ComponentType<EntityStore, MountedComponent> componentType() {
            return MountedComponent.getComponentType();
        }

        @Override public Query<EntityStore> getQuery() { return componentType(); }

        @Override public void onComponentAdded(Ref<EntityStore> rider, MountedComponent seat,
                                                Store<EntityStore> store, CommandBuffer<EntityStore> commands) {
            var cart = seat.getMountedToEntity();
            if (cart == null || !cart.isValid() || seat.getMovementControllerType() != MovementControllerType.Minecart
                    || store.getComponent(cart, MinecartComponent.getComponentType()) == null) return;
            commands.replaceComponent(rider, componentType(), MountedComponent.forEntity(cart, seat.getSeatIndex(),
                    seat.getAnchorNodeName(), new Vector3f(seat.getAttachmentOffset()), MovementControllerType.Passenger));
        }

        @Override public void onComponentSet(Ref<EntityStore> rider, MountedComponent old, MountedComponent seat,
                                              Store<EntityStore> store, CommandBuffer<EntityStore> commands) {}
        @Override public void onComponentRemoved(Ref<EntityStore> rider, MountedComponent seat,
                                                  Store<EntityStore> store, CommandBuffer<EntityStore> commands) {}
    }

    static final class DriveSystem extends TickingSystem<EntityStore> {
        private final ResourceType<EntityStore, Fleet> fleets;
        private final Query<EntityStore> carts = Query.and(MinecartComponent.getComponentType(),
                TransformComponent.getComponentType());

        DriveSystem(ResourceType<EntityStore, Fleet> fleets) { this.fleets = fleets; }

        @Override public Set<Dependency<EntityStore>> getDependencies() {
            return Set.of(new SystemDependency<>(Order.AFTER, MountSystems.HandleMountInput.class));
        }

        @Override public void tick(float dt, int systemIndex, Store<EntityStore> store) {
            var vehicles = new LinkedHashMap<Ref<EntityStore>, TransformComponent>();
            store.forEachChunk(carts, (ArchetypeChunk<EntityStore> chunk, CommandBuffer<EntityStore> _) -> {
                for (int i = 0; i < chunk.size(); i++)
                    vehicles.put(chunk.getReferenceTo(i), chunk.getComponent(i, TransformComponent.getComponentType()));
            });
            store.getResource(fleets).tick(dt, store, vehicles);
        }
    }
}
