package pandi.railway;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.protocol.ApplyLookType;
import com.hypixel.hytale.protocol.AttachedToType;
import com.hypixel.hytale.protocol.ClientCameraView;
import com.hypixel.hytale.protocol.PositionDistanceOffsetType;
import com.hypixel.hytale.protocol.RotationType;
import com.hypixel.hytale.protocol.ServerCameraSettings;
import com.hypixel.hytale.protocol.packets.camera.SetServerCamera;
import com.hypixel.hytale.server.core.entity.entities.player.CameraManager;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.gamemode.GameModeTypes;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

/** Keep the eye on the seated player. Only the client's view direction trails the turn. */
final class RideCamera {
    static final float SEAT_HEIGHT = 24.5f / 32;
    private static final double PLAYER_MOUNT = 45.0 / 64;

    private RideCamera() {}

    static void align(TransformComponent rider, Train.Pose pose) {
        // Rotate the seat, not the standing player's eye height, around the axle.
        // Both pitch and the forward vector reverse for an opposite-facing car.
        double downhill = SEAT_HEIGHT * Math.sin(pose.pitch());
        rider.getPosition().set(pose.x() + downhill * Math.sin(pose.yaw()),
                pose.y() + SEAT_HEIGHT * Math.cos(pose.pitch()) - PLAYER_MOUNT,
                pose.z() + downhill * Math.cos(pose.yaw()));
    }

    static void enter(PlayerRef rider) {
        var view = new ServerCameraSettings();
        view.attachedToType = AttachedToType.LocalPlayer;
        view.followAttachedEntity = true;
        view.eyeOffset = true;
        view.isFirstPerson = true;
        view.positionDistanceOffsetType = PositionDistanceOffsetType.None;
        view.positionLerpSpeed = 1;
        view.rotationType = RotationType.AttachedToPlusOffset;
        view.rotationLerpSpeed = .14f;
        view.applyLookType = ApplyLookType.LocalPlayerLookOrientation;
        view.allowPitchControls = true;
        view.displayReticle = true;
        rider.getPacketHandler().writeNoCache(new SetServerCamera(ClientCameraView.Custom, true, view));
    }

    static void exit(Ref<EntityStore> ref, PlayerRef rider) {
        var store = ref.getStore();
        var mode = GameModeTypes.getCurrentType(ref,store);
        if (mode != null && mode.getLockedCameraView() != null) {
            rider.getPacketHandler().writeNoCache(new SetServerCamera(mode.getLockedCameraView(),true,null));
            return;
        }
        var manager = store.getComponent(ref,CameraManager.getComponentType());
        if (manager != null) manager.resetCamera(rider);
        else rider.getPacketHandler().writeNoCache(new SetServerCamera(ClientCameraView.Custom,false,null));
    }
}
