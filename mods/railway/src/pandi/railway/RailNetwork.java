package pandi.railway;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.RefSystem;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.Rotation;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import pandi.railway.Track.Cell;
import pandi.railway.Track.Dir;

import java.util.*;

/** World-local index. A section's palette is searched only after a change or a load. */
final class RailNetwork implements Resource<ChunkStore> {
    private static final Dir[] DIRECTIONS = Dir.values();
    private final Map<Ref<ChunkStore>,Section> sections = new HashMap<>();
    private final Set<Cell> occupied = new HashSet<>();
    private final Set<Cell> changed = new HashSet<>();
    private final Set<Cell> waiting = new HashSet<>();
    private final Map<Track,Variant> variants = new HashMap<>();
    private final IntArrayList ids = new IntArrayList();
    private boolean loaded;

    @Override public RailNetwork clone() { return new RailNetwork(); }

    private record Variant(int id, int rotation) {}

    private boolean init() {
        var types = BlockType.getAssetMap();
        var rail = types.getAsset("Rail");
        if (rail == null) return false;
        String[] states = {"Corner_Left","Corner_Right","T","Cross","Slope","Buffer","SlopeBuffer"};
        // Another pack might replace Rail. Don't rewrite any blocks if its states are missing.
        for (String state : states)
            if (rail.getBlockForState(state) == null) return false;
        ids.add(types.getIndex("Rail"));
        for (String state : states) ids.add(types.getIndex(rail.getBlockKeyForState(state)));
        // Use the same rotated rail points as the train, including mirrored bends.
        for (Rotation yaw : Rotation.VALUES) {
            int rotation = RotationTuple.index(yaw,Rotation.None,Rotation.None);
            for (int id : ids) {
                var track = WorldTrack.decode(types.getAsset(id),rotation);
                if (track != null) variants.putIfAbsent(track,new Variant(id,rotation));
            }
        }
        for (String old : RailInventory.LEGACY)
            if (types.getAsset(old) != null) ids.add(types.getIndex(old));
        return true;
    }

    private static final class Section {
        final ChunkSection location;
        final BlockSection blocks;
        int stamp = Integer.MIN_VALUE;
        List<Cell> rails = List.of();

        Section(ChunkSection location, BlockSection blocks) {
            this.location = location;
            this.blocks = blocks;
        }

        Cell cell(int index) {
            return new Cell(ChunkUtil.minBlock(location.getX()) + ChunkUtil.xFromIndex(index),
                    ChunkUtil.minBlock(location.getY()) + ChunkUtil.yFromIndex(index),
                    ChunkUtil.minBlock(location.getZ()) + ChunkUtil.zFromIndex(index));
        }
    }

    static final class Sections extends RefSystem<ChunkStore> {
        private final ResourceType<ChunkStore,RailNetwork> key;
        private final Query<ChunkStore> query = Query.and(ChunkSection.getComponentType(),BlockSection.getComponentType());

        Sections(ResourceType<ChunkStore,RailNetwork> key) { this.key = key; }
        @Override public Query<ChunkStore> getQuery() { return query; }

        @Override public void onEntityAdded(Ref<ChunkStore> ref, AddReason reason, Store<ChunkStore> store,
                                             CommandBuffer<ChunkStore> commands) {
            if (ChunkGrid.getParentChunkGrid(commands,ref) != store.getExternalData()) return;
            var network = store.getResource(key);
            network.sections.put(ref,new Section(commands.getComponent(ref,ChunkSection.getComponentType()),
                    commands.getComponent(ref,BlockSection.getComponentType())));
            network.loaded = true;
        }

        @Override public void onEntityRemove(Ref<ChunkStore> ref, RemoveReason reason, Store<ChunkStore> store,
                                              CommandBuffer<ChunkStore> commands) {
            var network = store.getResource(key);
            var section = network.sections.remove(ref);
            if (section == null) return;
            for (Cell cell : section.rails) {
                network.occupied.remove(cell);
                network.changed.add(cell);
                network.waiting.remove(cell);
            }
        }
    }

    private void refresh(Section section) {
        var blocks = section.blocks;
        int stamp = blocks.getLocalChangeCounter();
        if (stamp == section.stamp) return;
        section.stamp = stamp;
        for (Cell old : section.rails) {
            occupied.remove(old);
            changed.add(old); // The last rail in this section may have been removed.
        }
        if (!blocks.containsAny(ids)) {
            section.rails = List.of();
            return;
        }
        var found = new ArrayList<Cell>();
        // find holds a read lock. Never write blocks inside its callback.
        blocks.find(ids,(int index) -> found.add(section.cell(index)));
        section.rails = found;
        occupied.addAll(found);
        changed.addAll(found);
    }

    void update(ChunkStore chunks) {
        if (ids.isEmpty() && !init()) return;
        for (Section section : sections.values()) refresh(section);
        if (loaded) {
            changed.addAll(waiting);
            waiting.clear();
            loaded = false;
        }
        if (changed.isEmpty()) return;
        var affected = new HashSet<Cell>();
        for (Cell cell : changed) {
            if (occupied.contains(cell)) affected.add(cell);
            for (Dir dir : DIRECTIONS) for (int dy=-1; dy<=1; dy++) {
                Cell next = cell.step(dir,dy);
                if (occupied.contains(next)) affected.add(next);
            }
        }
        changed.clear();
        // An uphill neighbour may have gained or lost a ramp at its lower end.
        for (Cell cell : List.copyOf(affected)) for (Dir dir : DIRECTIONS) {
            Cell high = cell.step(dir,1);
            if (occupied.contains(high)) affected.add(high);
        }
        for (Cell cell : affected) apply(chunks,cell);
    }

    private void apply(ChunkStore chunks, Cell cell) {
        int x = cell.x(), y = cell.y(), z = cell.z();
        var ref = chunks.getChunkSectionReferenceAtBlock(x,y,z);
        var section = sections.get(ref);
        if (section == null || !ref.isValid()) return;
        var column = section.location.getChunkColumnReference();
        if (column == null || !column.isValid()) return;
        int old = section.blocks.get(x,y,z);
        if (!ids.contains(old) || section.blocks.getFiller(x,y,z)!=0) return;

        // A missing section is unknown, not a gap. Retry the edge when its neighbour loads.
        waiting.remove(cell);
        Track shape = RailLayout.resolve(cell,other -> {
            if (!ChunkUtil.isSameChunkSection(x,y,z,other.x(),other.y(),other.z())
                    && !sections.containsKey(chunks.getChunkSectionReferenceAtBlock(other.x(),other.y(),other.z())))
                waiting.add(cell);
            return occupied.contains(other);
        });
        if (waiting.contains(cell)) return;
        int yaw = section.blocks.getRotationIndex(x,y,z);
        Variant target = shape.ports() == 0 ? new Variant(ids.getInt(0),yaw) : variants.get(shape);
        if (target == null || (target.id == old && target.rotation == yaw)) return;
        BlockOperations.setBlock(chunks,ref,x,y,z,target.id,BlockType.getAssetMap().getAsset(target.id),
                target.rotation,0,SetBlockSettings.NO_SEND_PARTICLES | SetBlockSettings.NO_UPDATE_NEIGHBOR_CONNECTIONS);
    }
}
