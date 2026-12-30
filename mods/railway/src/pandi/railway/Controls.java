package pandi.railway;

import java.util.EnumSet;

/** Per-rider input. Simultaneous opposite keys cancel one another. */
final class Controls {
    enum Key { Forward, Back, Left, Right }
    private final EnumSet<Key> held = EnumSet.noneOf(Key.class);

    private boolean freshPedal;

    void set(Key key, boolean pressed) {
        if (pressed && (key == Key.Forward || key == Key.Back) && !held.contains(key)) freshPedal = true;
        if (pressed) held.add(key);
        else held.remove(key);
    }

    int pedal() { return axis(Key.Forward,Key.Back); }
    int turn() { return axis(Key.Right,Key.Left); }

    boolean takeStart() {
        boolean start = freshPedal && pedal() != 0;
        freshPedal = false;
        return start;
    }

    void releasePedals() {
        freshPedal = false;
        held.remove(Key.Forward);
        held.remove(Key.Back);
    }

    private int axis(Key positive, Key negative) {
        return Boolean.compare(held.contains(positive),held.contains(negative));
    }
}
