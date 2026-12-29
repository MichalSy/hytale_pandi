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
import pandi.railway.Track.Cell;
import pandi.railway.Track.Dir;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

/** Visual only. Never replace user blocks or serialize a second rail into the save. */
final class BufferStops {
    record End(Cell cell, Dir facing, int rise) {}

    private final HashMap<End, Ref<EntityStore>> visible = new HashMap<>();
    private final Set<End> wanted = new HashSet<>();

    void approach(Track.Map map, Cell cell, Dir heading) {
        for (int i = 0; i <= 6; i++) {
            Track track = map.at(cell);
            if (track == null || Integer.bitCount(track.ports()) == 1) return; // built-in buffer
            var exits = map.exits(cell);
            exits.remove(heading.back());
            if (exits.isEmpty()) {
                wanted.add(new End(cell, heading, track.level(heading)));
                return;
            }
            if (exits.size() != 1) return; // wait for the driver's decision
            heading = exits.getFirst();
            cell = map.neighbor(cell, heading);
        }
    }

    void update(Store<EntityStore> store) {
        visible.entrySet().removeIf(entry -> {
            var ref = entry.getValue();
            if (!ref.isValid()) return true;
            if (wanted.contains(entry.getKey())) return false;
            store.removeEntity(ref, RemoveReason.REMOVE);
            return true;
        });
        for (var end : wanted) visible.computeIfAbsent(end, key -> spawn(store, key));
        wanted.clear();
    }

    private static Ref<EntityStore> spawn(Store<EntityStore> store, End end) {
        var asset = ModelAsset.getAssetMap().getAsset("Pandi_Rail_Stop");
        if (asset == null) return null;
        Cell cell = end.cell();
        Dir dir = end.facing();
        var pos = new Vector3d(cell.x() + .5, cell.y() + end.rise(), cell.z() + .5);
        var orientation = new Rotation3f(0, (float)Math.atan2(-dir.x, -dir.z), 0);
        var holder = EntityStore.REGISTRY.newHolder();
        holder.ensureComponent(EntityStore.REGISTRY.getNonSerializedComponentType());
        holder.addComponent(NetworkId.getComponentType(), new NetworkId(store.getExternalData().takeNextNetworkId()));
        holder.addComponent(TransformComponent.getComponentType(), new TransformComponent(pos, orientation));
        holder.addComponent(ModelComponent.getComponentType(), new ModelComponent(Model.createUnitScaleModel(asset)));
        return store.addEntity(holder, AddReason.SPAWN);
    }
}
