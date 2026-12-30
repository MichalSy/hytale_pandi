package pandi.railway;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

/** One non-interactive drawbar between neighbouring chassis. Never saved as a world entity. */
final class Couplers {
    private final HashMap<Set<Ref<EntityStore>>,Ref<EntityStore>> bars = new HashMap<>();
    private final Set<Set<Ref<EntityStore>>> used = new HashSet<>();

    void link(Store<EntityStore> store, Ref<EntityStore> front, Ref<EntityStore> rear,
              Train.Pose a, Train.Pose b) {
        var key = Set.of(front,rear);
        double dx = a.x()-b.x(), dy = a.y()-b.y(), dz = a.z()-b.z();
        var midpoint = new Vector3d((a.x()+b.x())*.5,(a.y()+b.y())*.5+.26,(a.z()+b.z())*.5);
        var rotation = new Rotation3f((float)Math.atan2(dy,Math.hypot(dx,dz)),(float)Math.atan2(-dx,-dz),0);
        used.add(key);
        var bar = bars.get(key);
        if (bar != null && bar.isValid()) {
            var transform = store.getComponent(bar,TransformComponent.getComponentType());
            transform.setPosition(midpoint);
            transform.setRotation(rotation);
            return;
        }
        var model = ModelAsset.getAssetMap().getAsset("Pandi_Rail_Coupler");
        if (model == null) return;
        var holder = EntityStore.REGISTRY.newHolder();
        holder.ensureComponent(EntityStore.REGISTRY.getNonSerializedComponentType());
        holder.addComponent(NetworkId.getComponentType(),new NetworkId(store.getExternalData().takeNextNetworkId()));
        holder.addComponent(TransformComponent.getComponentType(),new TransformComponent(midpoint,rotation));
        holder.addComponent(ModelComponent.getComponentType(),new ModelComponent(Model.createUnitScaleModel(model)));
        bars.put(key,store.addEntity(holder,AddReason.SPAWN));
    }

    void update(Store<EntityStore> store) {
        bars.entrySet().removeIf(entry -> {
            if (!entry.getValue().isValid()) return true;
            if (used.contains(entry.getKey())) return false;
            store.removeEntity(entry.getValue(),RemoveReason.REMOVE);
            return true;
        });
        used.clear();
    }
}
