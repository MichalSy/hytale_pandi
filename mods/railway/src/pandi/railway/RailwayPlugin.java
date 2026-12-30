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
import com.hypixel.hytale.server.core.event.events.player.PlayerInputActionEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.Set;

public final class RailwayPlugin extends JavaPlugin {
    public RailwayPlugin(JavaPluginInit init) { super(init); }

    @Override protected void setup() {
        getEventRegistry().registerGlobal(PlayerReadyEvent.class, RailInventory::onReady);
        var networks = getChunkStoreRegistry().registerResource(RailNetwork.class,RailNetwork::new);
        getChunkStoreRegistry().registerSystem(new RailNetwork.Sections(networks));
        var registry = getEntityStoreRegistry();
        var fleets = registry.registerResource(Fleet.class, Fleet::new);
        registry.registerSystem(new RailInventory());
        registry.registerSystem(new CartInteraction());
        registry.registerSystem(new SeatSystem());
        registry.registerSystem(new DriveSystem(fleets,networks));
        for (Controls.Key key : Controls.Key.values()) {
            String id = "Pandi_Rail_" + key.name();
            registerInputAction(PlayerInputActionEvent.Started.class, id, event ->
                    input(event, fleets, key, true));
            registerInputAction(PlayerInputActionEvent.Completed.class, id, event ->
                    input(event, fleets, key, false));
            registerInputAction(PlayerInputActionEvent.Canceled.class, id, event ->
                    input(event, fleets, key, false));
        }
        getCommandRegistry().registerCommand(new TrainCommand((rider, action) ->
                rider.getStore().getResource(fleets).control(rider, action)));
    }

    private static void input(PlayerInputActionEvent event, ResourceType<EntityStore, Fleet> fleets,
                              Controls.Key key, boolean pressed) {
        var rider = event.getPlayerRef();
        if (!rider.isValid()) return;
        var store = rider.getStore();
        var seat = store.getComponent(rider, MountedComponent.getComponentType());
        if (seat == null || seat.getMountedToEntity() == null) return;
        var cart = seat.getMountedToEntity();
        if (!cart.isValid() || store.getComponent(cart, MinecartComponent.getComponentType()) == null) return;
        store.getResource(fleets).input(rider,key,pressed);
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
            // Hytale uses the Cart anchor defined by our model, with the
            // corresponding world-space offset as fallback if it is missing.
            boolean stock = "Rail_Kart".equals(store.getComponent(cart,MinecartComponent.getComponentType()).getSourceItem());
            String anchor = stock ? "Cart" : seat.getAnchorNodeName();
            var offset = stock ? new Vector3f(0,24.5f/32,4.5f/32) : new Vector3f(seat.getAttachmentOffset());
            commands.replaceComponent(rider, componentType(), MountedComponent.forEntity(cart, seat.getSeatIndex(),
                    anchor, offset, MovementControllerType.Passenger));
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

        private final ResourceType<ChunkStore, RailNetwork> networks;

        DriveSystem(ResourceType<EntityStore, Fleet> fleets, ResourceType<ChunkStore, RailNetwork> networks) {
            this.fleets = fleets;
            this.networks = networks;
        }

        @Override public Set<Dependency<EntityStore>> getDependencies() {
            return Set.of(new SystemDependency<>(Order.AFTER, MountSystems.HandleMountInput.class));
        }

        @Override public void tick(float dt, int systemIndex, Store<EntityStore> store) {
            var chunks = store.getExternalData().getWorld().getChunkStore();
            chunks.getStore().getResource(networks).update(chunks);
            var vehicles = new LinkedHashMap<Ref<EntityStore>, TransformComponent>();
            store.forEachChunk(carts, (ArchetypeChunk<EntityStore> chunk, CommandBuffer<EntityStore> _) -> {
                for (int i = 0; i < chunk.size(); i++)
                    vehicles.put(chunk.getReferenceTo(i), chunk.getComponent(i, TransformComponent.getComponentType()));
            });
            store.getResource(fleets).tick(dt, store, vehicles);
        }
    }
}
