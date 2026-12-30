package pandi.railway;

import java.util.EnumSet;

/** Per-rider input. Simultaneous opposite keys cancel one another. */
final class Controls {
    enum Key { Forward, Back, Left, Right, View }
    private final EnumSet<Key> held = EnumSet.noneOf(Key.class);

    private boolean freshPedal;
    private boolean hasForward;

    void set(Key key, boolean pressed) {
        if (pressed && (key == Key.Forward || key == Key.Back) && !held.contains(key)) freshPedal = true;
        if (pressed) held.add(key);
        else held.remove(key);
    }

    int pedal() { return axis(Key.Forward,Key.Back); }
    int turn() { return axis(Key.Right,Key.Left); }

    /** Latch the view once on a fresh W press at rest. Releasing W while
     * moving never arms a delayed turn. S stays relative to the chosen W axis. */
    boolean chooseAxis(boolean stopped) {
        boolean choose = stopped && freshPedal && pedal()!=0 && (pedal()>0 || !hasForward);
        freshPedal = false;
        hasForward |= choose;
        return choose;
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
