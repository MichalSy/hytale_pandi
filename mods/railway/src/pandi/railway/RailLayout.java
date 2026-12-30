package pandi.railway;

import java.util.function.Predicate;
import pandi.railway.Track.Cell;
import pandi.railway.Track.Dir;

/** Connectivity depends on occupied cells only, never on a neighbour's previous model or yaw. */
final class RailLayout {
    private static final Dir[] DIRECTIONS = Dir.values();

    // A slope occupies the lower tile. A bend or junction needs a level landing.
    // Avoid turning an existing level line into ramps beside a parallel higher line.
    static Dir ascent(Cell cell, Predicate<Cell> rail) {
        Dir approach = null, higher = null;
        int options = 0;
        for (Dir dir : DIRECTIONS) {
            if (rail.test(cell.step(dir,0)) || rail.test(cell.step(dir,-1))) {
                if (approach != null) return null;
                approach = dir;
            } else if (rail.test(cell.step(dir,1))) {
                higher = dir;
                options++;
            }
        }
        if (options == 0) return null;
        if (approach == null) return options == 1 ? higher : null;
        return rail.test(cell.step(approach.back(),1)) ? approach.back() : null;
    }

    static Track resolve(Cell cell, Predicate<Cell> rail) {
        Dir uphill = ascent(cell,rail);
        int ports = 0;
        for (Dir dir : DIRECTIONS) {
            if (uphill != null && dir != uphill && dir != uphill.back()) continue;
            Cell lower = cell.step(dir,-1);
            if (dir == uphill || rail.test(cell.step(dir,0))
                    || (rail.test(lower) && ascent(lower,rail) == dir.back()))
                ports |= 1 << dir.ordinal();
        }
        return new Track(ports,uphill);
    }
}
