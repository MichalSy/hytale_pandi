package pandi.railway;

import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import org.joml.Vector3fc;
import org.joml.Vector3dc;
import pandi.railway.Track.Cell;
import pandi.railway.Track.Dir;

import java.util.HashMap;

/** One-tick view. Neighbours are read from loaded sections, including across chunk boundaries. */
final class WorldTrack implements Track.Map {
    private final ChunkStore chunks;
    private final HashMap<Cell, Track> cache = new HashMap<>();

    WorldTrack(ChunkStore chunks) { this.chunks = chunks; }

    @Override public Track at(Cell cell) {
        if (!cache.containsKey(cell)) cache.put(cell, read(cell));
        return cache.get(cell);
    }

    Cell locate(Vector3dc position) {
        int x = (int)Math.floor(position.x());
        int y = (int)Math.floor(position.y());
        int z = (int)Math.floor(position.z());
        for (int base = y; base >= y - 1; base--) {
            Cell cell = new Cell(x, base, z);
            Track track = at(cell);
            if (track == null) continue;
            double height = base + track.height();
            Dir slope = track.uphill();
            if (slope != null)
                height += (position.x() - x - .5) * slope.x + (position.z() - z - .5) * slope.z;
            if (Math.abs(height - position.y()) < .35) return cell;
        }
        return null;
    }

    private Track read(Cell cell) {
        int x = cell.x(), y = cell.y(), z = cell.z();
        var ref = chunks.getChunkSectionReferenceAtBlock(x, y, z);
        if (ref == null || !ref.isValid()) return null;
        var section = chunks.getStore().getComponent(ref, BlockSection.getComponentType());
        if (section == null) return null;
        var type = BlockType.getAssetMap().getAsset(section.get(x, y, z));
        if (type == null) return null;
        return decode(type,section.getRotationIndex(x,y,z));
    }

    static Track decode(BlockType type, int rotation) {
        var rail = type.getRailConfig(rotation);
        if (rail == null || rail.points == null || rail.points.length < 2) return null;
        Vector3fc first = rail.points[0].point, last = rail.points[rail.points.length-1].point;
        Dir a = Dir.nearest(first.x() - .5, first.z() - .5);
        Dir b = Dir.nearest(last.x() - .5, last.z() - .5);
        // Hytale 0.8.3 uses straight rail points on both junction models.
        String model = type.getCustomModel();
        if ("Blocks/PandiRailway/Buffer.blockymodel".equals(model)) return Track.of(null,b);
        if ("Blocks/PandiRailway/SlopeBuffer.blockymodel".equals(model)) return Track.of(a,a);
        if ("Pandi_Rail_Switch".equals(type.getId()) || "Blocks/Tinkering/Rails/Rail_T.blockymodel".equals(model))
            return Track.of(null, b, b.turn(1), b.turn(-1));
        if ("Blocks/Tinkering/Rails/Rail_Cross.blockymodel".equals(model))
            return Track.of(null, Dir.values());
        return Track.of(first.y() > 1 ? a : last.y() > 1 ? b : null, a, b);
    }
}
