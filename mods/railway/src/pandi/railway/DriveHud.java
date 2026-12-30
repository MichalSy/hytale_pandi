package pandi.railway;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.HudComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.event.events.player.RemovedPlayerFromWorldEvent;
import com.hypixel.hytale.server.core.ui.Anchor;
import com.hypixel.hytale.server.core.ui.Value;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

/** Each rider sees the same train speed, including coasting and the zero crossing when braking. */
final class DriveHud extends CustomUIHud {
    private static final String KEY = "PandiRailwayDrive";
    private static final int STEPS = 120; // 11 by 11 frames, including both endpoints
    private Reading reading;
    private final boolean restoreHotbar;

    private DriveHud(PlayerRef ref, Reading reading, boolean restoreHotbar) {
        super(ref,KEY);
        this.reading = reading;
        this.restoreHotbar = restoreHotbar;
    }

    // One block is one metre. Only the number is rounded to whole km/h.
    record Reading(int kmh, int gripTop, int needle) {
        static Reading from(double signedSpeed) {
            double speed = Math.min(Train.MAX_SPEED,Math.abs(signedSpeed));
            double ratio = speed / Train.MAX_SPEED;
            int kmh = speed == 0 ? 0 : Math.max(1,(int)Math.round(speed*3.6));
            int travel = (int)Math.signum(signedSpeed) * Math.max(1,(int)Math.round(49*ratio));
            return new Reading(kmh,58-travel,(int)Math.round(STEPS*ratio));
        }
    }

    private static Anchor square(int left, int top, int size) {
        var anchor = new Anchor();
        anchor.setLeft(Value.of(left));
        anchor.setTop(Value.of(top));
        anchor.setWidth(Value.of(size));
        anchor.setHeight(Value.of(size));
        return anchor;
    }

    private static void draw(UICommandBuilder ui, Reading next, Reading last) {
        if (last == null || last.gripTop != next.gripTop)
            ui.setObject("#Grip.Anchor",square(3,next.gripTop,36));
        if (last == null || last.kmh != next.kmh)
            ui.set("#Speed.Text",Integer.toString(next.kmh));
        if (last == null || last.needle != next.needle) {
            // The first and last painted ticks sit 122 degrees either side of twelve o'clock.
            double angle = Math.toRadians(122) * (2.0 * next.needle / STEPS - 1);
            int x = 60 + (int)Math.round(41 * Math.sin(angle));
            int y = 60 - (int)Math.round(41 * Math.cos(angle));
            ui.setObject("#Indicator.Anchor",square(x,y,32));
            ui.set("#Indicator.Background",Value.ref("Hud/PandiRailway/Needles.ui","Frame"+next.needle));
        }
    }

    @Override protected void build(UICommandBuilder ui) {
        ui.append("Hud/PandiRailway/Drive.ui");
        draw(ui,reading,null);
    }

    private void change(Reading next) {
        if (reading.equals(next)) return;
        var ui = new UICommandBuilder();
        draw(ui,next,reading);
        reading = next;
        update(false,ui);
    }

    static void sync(Store<EntityStore> store, Ref<EntityStore> rider, PlayerRef ref, double signedSpeed) {
        var player = store.getComponent(rider,Player.getComponentType());
        if (player == null) return;
        var manager = player.getHudManager();
        var current = manager.getCustomHud(KEY);
        var reading = Reading.from(signedSpeed);
        if (current == null) {
            boolean visible = manager.getVisibleHudComponents().contains(HudComponent.Hotbar);
            manager.addCustomHud(ref,new DriveHud(ref,reading,visible));
            if (visible) manager.hideHudComponents(ref,HudComponent.Hotbar);
        } else if (current instanceof DriveHud hud) hud.change(reading);
    }

    static void hide(Store<EntityStore> store, Ref<EntityStore> rider, PlayerRef ref) {
        hide(store.getComponent(rider,Player.getComponentType()),ref);
    }

    static void leaveWorld(RemovedPlayerFromWorldEvent event) {
        var holder = event.getHolder();
        hide(holder.getComponent(Player.getComponentType()),holder.getComponent(PlayerRef.getComponentType()));
    }

    private static void hide(Player player, PlayerRef ref) {
        if (player == null || ref == null) return;
        var manager = player.getHudManager();
        if (manager.getCustomHud(KEY) instanceof DriveHud hud) {
            manager.removeCustomHud(ref,KEY);
            if (hud.restoreHotbar) manager.showHudComponents(ref,HudComponent.Hotbar);
        }
    }
}
