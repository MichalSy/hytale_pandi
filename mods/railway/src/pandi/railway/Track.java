package pandi.railway;

import java.util.ArrayList;
import java.util.List;

/** A port is at the base level of a cell, or one block higher at the top of a ramp. */
record Track(int ports, Dir uphill) {
    enum Dir {
        N(0,-1), E(1,0), S(0,1), W(-1,0);
        final int x, z;
        Dir(int x, int z) { this.x = x; this.z = z; }
        Dir turn(int quarterTurns) { return values()[(ordinal() + quarterTurns) & 3]; }
        Dir back() { return turn(2); }

        static Dir nearest(double x, double z) {
            if (Math.abs(x) > Math.abs(z)) return x > 0 ? E : W;
            return z > 0 ? S : N;
        }
    }

    record Cell(int x, int y, int z) {
        Cell step(Dir dir, int dy) { return new Cell(x + dir.x, y + dy, z + dir.z); }
        Dir towards(Cell other) { return Dir.nearest(other.x - x, other.z - z); }
    }

    static Track of(Dir uphill, Dir... ends) {
        int mask = 0;
        for (Dir end : ends) mask |= 1 << end.ordinal();
        return new Track(mask, uphill);
    }

    boolean has(Dir dir) { return (ports & (1 << dir.ordinal())) != 0; }
    int level(Dir dir) { return uphill == dir ? 1 : 0; }
    double height() { return uphill == null ? 0.1 : 0.6; }

    interface Map {
        // Null means no track, including unloaded chunks. Never generate terrain for a cart.
        Track at(Cell cell);

        default Cell neighbor(Cell from, Dir dir) {
            Track piece = at(from);
            if (piece == null || !piece.has(dir)) return null;
            int edge = piece.level(dir);
            for (int down = 0; down <= 1; down++) {
                Cell to = from.step(dir, edge - down);
                Track next = at(to);
                if (next != null && next.has(dir.back()) && next.level(dir.back()) == down) return to;
            }
            return null;
        }

        default List<Dir> exits(Cell from) {
            List<Dir> result = new ArrayList<>(4);
            for (Dir dir : Dir.values()) if (neighbor(from, dir) != null) result.add(dir);
            return result;
        }

        default boolean linked(Cell a, Cell b) {
            return b.equals(neighbor(a, a.towards(b)));
        }
    }
}
