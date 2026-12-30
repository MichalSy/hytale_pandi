package smoke;

import com.hypixel.hytale.builtin.mounts.*;
import com.hypixel.hytale.builtin.mounts.vehicle.MinecartComponent;
import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.RefChangeSystem;
import com.hypixel.hytale.event.IEventDispatcher;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.ApplyLookType;
import com.hypixel.hytale.protocol.AttachedToType;
import com.hypixel.hytale.protocol.ClientCameraView;
import com.hypixel.hytale.protocol.InputKey;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.MovementControllerType;
import com.hypixel.hytale.protocol.PlayerSkin;
import com.hypixel.hytale.protocol.RotationType;
import com.hypixel.hytale.protocol.ServerCameraSettings;
import com.hypixel.hytale.protocol.ToClientPacket;
import com.hypixel.hytale.protocol.packets.camera.CameraShakeEffect;
import com.hypixel.hytale.protocol.packets.camera.SetServerCamera;
import com.hypixel.hytale.protocol.packets.entities.PlayAnimation;
import com.hypixel.hytale.server.core.*;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.*;
import com.hypixel.hytale.server.core.asset.type.inputaction.InputActionDefinition;
import com.hypixel.hytale.server.core.asset.type.item.config.CraftingRecipe;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.asset.type.itemanimation.config.ItemPlayerAnimations;
import com.hypixel.hytale.server.core.asset.type.model.config.*;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.hypixel.hytale.server.core.cosmetics.CosmeticsModule;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.ecs.InventoryActiveSlotRequestEvent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.SimpleItemContainer;
import com.hypixel.hytale.server.core.event.events.player.PlayerInputActionEvent;
import com.hypixel.hytale.server.core.modules.entity.component.*;
import com.hypixel.hytale.server.core.modules.entity.player.*;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.modules.interaction.BlockHarvestUtils;
import com.hypixel.hytale.server.core.modules.interaction.Interactions;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.RootInteraction;
import com.hypixel.hytale.server.core.plugin.*;
import com.hypixel.hytale.server.core.universe.*;
import com.hypixel.hytale.server.core.universe.world.*;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.*;
import java.util.*;
import java.util.function.IntConsumer;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3fc;
/**
 * Railway integration checks for a disposable 0.8.3 world.
 * Run trainsmoke with CASE=seat (default) or CASE=coupling. TWO=1 adds a second rider.
 * Tests real cart entities, movement queues, mount components and server input events.
 * Client rendering, key bindings and the physical act of clicking Use are not simulated.
 * Each scenario builds rails in the test world and shuts down its server when complete.
 */
public class Smoke extends JavaPlugin {
    private static final float NORTH = 0, SOUTH = (float) Math.PI;
    private static final int TRACK_Y = 248;
    private static final double CART_Y = TRACK_Y + .1;
    private static final int SEAT_END = 161;
    private static final String ANIMATIONS = "PandiRailway";
    private static final String KNEEL = "PandiRailKneel";
    private static final String REVERSE = KNEEL + "Reverse";
    private static final Set<String> POSES = Set.of(KNEEL, REVERSE);
    private static final boolean TWO = "1".equals(System.getenv("TWO"));
    private final Clock clock = new Clock();
    private final Set<String> problems = new LinkedHashSet<>();
    private final Map<Ref<EntityStore>, RiderCheck> riders = new LinkedHashMap<>();
    private final Map<Ref<EntityStore>, CartCheck> carts = new LinkedHashMap<>();
    private BendCheck bendView;

    public Smoke(JavaPluginInit init) {
        super(init);
    }

    /** Schedule observations against accumulated world ticks instead of wall time. */
    static final class Clock extends com.hypixel.hytale.component.system.tick.TickingSystem<EntityStore> {
        volatile Store<EntityStore> target;
        double elapsed;
        int step;
        IntConsumer sample;

        @Override
        public void tick(float dt, int index, Store<EntityStore> store) {
            if (store != target)
                return;
            elapsed += Math.min(.15, dt);
            // Observe orientation and wheel phase every tick, even between 100 ms input steps.
            int current = elapsed + 1e-6 < .1 * (step + 1) ? 0 : ++step;
            // Do entity queries outside the ECS iteration, on the same world thread.
            store.getExternalData().getWorld().execute(() -> {
                if (target == store)
                    sample.accept(current);
            });
        }
    }

    @Override
    protected void setup() {
        getEntityStoreRegistry().registerSystem(clock);
        getEntityStoreRegistry().registerSystem(new RiderGuard<ModelComponent>() {
            @Override public ComponentType<EntityStore, ModelComponent> componentType() {
                return ModelComponent.getComponentType();
            }
        });
        getEntityStoreRegistry().registerSystem(new RiderGuard<PlayerSkinComponent>() {
            @Override public ComponentType<EntityStore, PlayerSkinComponent> componentType() {
                return PlayerSkinComponent.getComponentType();
            }
        });
        getCommandRegistry().registerCommand(new CommandBase("trainsmoke", "Railway integration checks") {
            @Override
            protected void executeSync(CommandContext context) {
                World world = Universe.get().getDefaultWorld();
                world.execute(() -> {
                    var chunks = world.getChunkStore();
                    var west = chunks.getChunkSectionReferenceAtBlockAsync(10, TRACK_Y, 10);
                    var east = chunks.getChunkSectionReferenceAtBlockAsync(33, TRACK_Y, 10);
                    west.thenAcceptBothAsync(east, (a,b) -> run(world,a,b), world)
                            .exceptionally(error -> {
                                finish(error);
                                return null;
                            });
                });
            }
        });
    }

    private void run(World world, Ref<ChunkStore> ref, Ref<ChunkStore> east) {
        if (RootInteraction.getAssetMap().getAsset("Pandi_Rail_Seated") == null)
            throw new AssertionError("missing seated hand binding");
        var cartPreview = BlockType.getAssetMap().getAsset("Rail_Kart");
        if (cartPreview == null || !"Items/PandiRailway/Cart.blockymodel".equals(cartPreview.getCustomModel()))
            throw new AssertionError("incorrect minecart item preview");
        var asset = ItemPlayerAnimations.getAssetMap().getAsset(ANIMATIONS);
        if (asset == null || !asset.getAnimations().keySet().equals(POSES))
            throw new AssertionError("expected forward and reverse kneeling poses in " + ANIMATIONS);
        for (String id : POSES) {
            var pose = asset.getAnimations().get(id);
            String path = "Characters/Animations/PandiRailway/" + id.substring("PandiRail".length()) + ".blockyanim";
            if (pose == null || !pose.looping || !path.equals(pose.thirdPerson) || !path.equals(pose.thirdPersonMoving))
                throw new AssertionError("missing looping third-person animation " + ANIMATIONS + "/" + id);
        }
        var store = world.getEntityStore().getStore();
        var chunks = world.getChunkStore().getStore();
        chunks.tryRemoveComponent(ref, ChunkStore.REGISTRY.getNonTickingComponentType());
        var section = chunks.getComponent(ref, ChunkSection.getComponentType());
        section.addKeepLoaded();
        section.resetActiveTimer();
        var blocks = chunks.getComponent(ref, BlockSection.getComponentType());
        chunks.tryRemoveComponent(east, ChunkStore.REGISTRY.getNonTickingComponentType());
        chunks.getComponent(east, ChunkSection.getComponentType()).addKeepLoaded();
        var adjacent = chunks.getComponent(east, BlockSection.getComponentType());
        var scenario = System.getenv().getOrDefault("CASE", "seat");
        System.out.println("SMOKE scenario=" + scenario + " two=" + TWO);
        var layout = new Layout(blocks, adjacent, "seat".equals(scenario));
        // Build and edit the tracks before spawning any carts. Wait real server ticks, not wall time.
        clock.sample = _ -> {
            try {
                section.resetActiveTimer();
                if (layout.ready()) {
                    clock.elapsed = 0;
                    clock.step = 0;
                    startRide(store, section, scenario);
                }
            } catch (Throwable error) {
                finish(error);
            }
        };
        clock.target = store;
    }

    private void startRide(Store<EntityStore> store, ChunkSection section, String scenario) {
        var sample = switch (scenario) {
            case "seat" -> seat(store);
            case "coupling" -> coupling(store);
            default -> throw new IllegalArgumentException("Expected CASE=seat or CASE=coupling");
        };
        int end = "seat".equals(scenario) ? SEAT_END : 109;
        var afterDismount = new HashMap<Ref<EntityStore>,Integer>();
        clock.sample = step -> {
            try {
                carts.forEach((car, check) -> check.observe(store, car));
                riders.forEach((rider, check) -> check.verifyAppearance(store, rider));
                if (bendView != null)
                    bendView.observe(store);
                if (step == 0)
                    return;
                section.resetActiveTimer();
                // Leave the simulated players alive long enough to observe dismount cleanup.
                if (step > end) {
                    if (step == end + 3) {
                        riders.forEach((rider, check) -> {
                            check.verifyPacket(store, rider, false);
                            if (check.views().size() != afterDismount.get(rider))
                                throw new AssertionError("only an active camera needs one release on dismount");
                        });
                        finish(null);
                    }
                    return;
                }
                sample.accept(step);
                verifySeats(store);
                if (step == end) {
                    riders.forEach((rider, check) -> {
                        afterDismount.put(rider, check.views().size() + (check.assisted() ? 1 : 0));
                        store.removeComponent(rider, MountedComponent.getComponentType());
                    });
                }
            } catch (Throwable error) {
                finish(error);
            }
        };
    }

    private void finish(Throwable failure) {
        clock.target = null;
        if (failure != null) {
            failure.printStackTrace();
            problems.add(failure.toString());
        }
        try {
            for (var rider : riders.keySet()) {
                if (rider.isValid())
                    rider.getStore().tryRemoveComponent(rider, PlayerRef.getComponentType());
            }
            System.out.println("SMOKE " + (problems.isEmpty() ? "PASS" : problems));
        } finally {
            HytaleServer.get().shutdownServer();
        }
    }

    /** Also catch replacements that are reverted before the next tick can observe them. */
    private abstract class RiderGuard<T extends Component<EntityStore>> extends RefChangeSystem<EntityStore, T> {
        @Override public Query<EntityStore> getQuery() { return componentType(); }

        @Override public void onComponentAdded(Ref<EntityStore> ref, T value, Store<EntityStore> store,
                                               CommandBuffer<EntityStore> commands) {}

        @Override public void onComponentSet(Ref<EntityStore> ref, T before, T after, Store<EntityStore> store,
                                             CommandBuffer<EntityStore> commands) {
            if (riders.containsKey(ref) && before != after)
                problems.add("replaced rider " + before.getClass().getSimpleName());
        }

        @Override public void onComponentRemoved(Ref<EntityStore> ref, T value, Store<EntityStore> store,
                                                 CommandBuffer<EntityStore> commands) {
            if (riders.containsKey(ref))
                problems.add("removed rider " + value.getClass().getSimpleName());
        }
    }

    /** Riding is a transient Action packet. Player components and their contents must be untouched. */
    private record RiderCheck(int mountedStep, ModelComponent model, PlayerSkinComponent skin,
                              com.hypixel.hytale.protocol.Model original, PlayerSkin originalSkin,
                              List<PlayAnimation> updates, List<SetServerCamera> views, boolean lockedBefore) {
        void verifyAppearance(Store<EntityStore> store, Ref<EntityStore> rider) {
            if (store.getComponent(rider, ModelComponent.getComponentType()) != model
                    || store.getComponent(rider, PlayerSkinComponent.getComponentType()) != skin)
                throw new AssertionError("replaced player model or skin component");
            if (!originalSkin.equals(skin.getPlayerSkin()))
                throw new AssertionError("modified player skin or clothing");
            var current = model.getModel().toPacket();
            if (!Objects.equals(original.assetId, current.assetId) || !Objects.equals(original.path, current.path)
                    || !Objects.equals(original.texture, current.texture) || original.scale != current.scale
                    || !Objects.equals(original.gradientSet, current.gradientSet)
                    || !Objects.equals(original.gradientId, current.gradientId)
                    || !Arrays.equals(original.attachments, current.attachments))
                throw new AssertionError("modified player model or attachments");
            if (!original.animationSets.equals(current.animationSets)
                    || !original.animationSets.keySet().equals(model.getModel().getAnimationSetMap().keySet())
                    || store.getComponent(rider, ActiveAnimationComponent.getComponentType()) != null)
                throw new AssertionError("rider animations changed outside the Action packet");
        }

        PlayAnimation action(Store<EntityStore> store, Ref<EntityStore> rider) {
            int entity = store.getComponent(rider, NetworkId.getComponentType()).getId();
            // The same viewer may also receive the other passenger's pose.
            return updates.reversed().stream().filter(p -> p.entityId == entity).findFirst()
                    .orElseThrow(() -> new AssertionError("no local rider Action"));
        }

        boolean assisted() {
            return !views.isEmpty() && views.getLast().isLocked;
        }

        static ServerCameraSettings assistedView(SetServerCamera packet) {
            var view = packet.cameraSettings;
            if (packet.clientCameraView != ClientCameraView.Custom || !packet.isLocked || view == null
                    || !view.isFirstPerson || view.distance != 0 || view.attachedToType != AttachedToType.LocalPlayer
                    || view.rotationType != RotationType.Custom || view.applyLookType != ApplyLookType.LocalPlayerLookOrientation
                    || !view.eyeOffset || !view.allowPitchControls
                    || view.rotation == null || !Float.isFinite(view.rotation.yaw) || !Float.isFinite(view.rotation.pitch)
                    || !Float.isFinite(view.rotation.roll))
                throw new AssertionError("expected assisted first-person view: " + packet);
            return view;
        }

        ServerCameraSettings customView() {
            if (!assisted()) throw new AssertionError("missing assist for rider mounted at step " + mountedStep);
            return assistedView(views.getLast());
        }

        // The native camera receives no selection packets. Each assist must end with exactly one reset.
        int verifyReleases() {
            boolean active = false;
            int releases = 0;
            for (var packet : views) {
                if (packet.isLocked) {
                    assistedView(packet);
                    active = true;
                } else {
                    if (!active || packet.clientCameraView != ClientCameraView.Custom || packet.cameraSettings != null)
                        throw new AssertionError("unexpected camera reset: " + packet);
                    active = false;
                    releases++;
                }
            }
            if (active) throw new AssertionError("camera still active for rider mounted at step " + mountedStep);
            return releases;
        }

        void untouched() {
            if (!views.isEmpty())
                throw new AssertionError("unexpected camera packet for rider mounted at step " + mountedStep + ": " + views.getFirst());
        }

        void nativeLook(Store<EntityStore> store, Ref<EntityStore> rider, double yaw, double pitch) {
            untouched();
            var head = store.getComponent(rider, HeadRotation.getComponentType()).getRotation();
            if (Math.abs(Math.IEEEremainder(head.yaw() - yaw, 2*Math.PI)) > .001 || Math.abs(head.pitch() - pitch) > .001)
                throw new AssertionError("native head look expected " + yaw + "/" + pitch + ", got " + head);
        }

        void slope(boolean uphill) {
            var rotation = customView().rotation;
            double signedPitch = uphill ? rotation.pitch : -rotation.pitch;
            // This grade rises to the south. The two passengers look in opposite directions.
            if (!(Math.cos(rotation.yaw - (uphill ? SOUTH : NORTH)) > .98 && signedPitch > .35 && signedPitch < .95))
                throw new AssertionError("wrong grade view uphill=" + uphill + " yaw=" + rotation.yaw
                        + " pitch=" + rotation.pitch + " mounted at step " + mountedStep);
            System.out.printf(Locale.ROOT, "SMOKE grade rider=%d uphill=%s yaw=%.3f pitch=%.3f%n",
                    mountedStep, uphill, rotation.yaw, rotation.pitch);
        }

        void verifyPacket(Store<EntityStore> store, Ref<EntityStore> rider, boolean mounted) {
            boolean locked = store.getComponent(rider,PreventInventoryAccess.getComponentType()) != null;
            if (locked != (mounted || lockedBefore))
                throw new AssertionError("incorrect inventory lock on rider, mounted=" + mounted);
            var bindings = store.getComponent(rider,Interactions.getComponentType());
            if (bindings != null && bindings.isOverrideAll())
                throw new AssertionError("global interaction override also blocks driving");
            String swap = bindings == null ? null : bindings.getInteractionId(InteractionType.SwapFrom);
            if (!Objects.equals(swap,mounted ? "Pandi_Rail_Seated" : lockedBefore ? "Block_Primary" : null))
                throw new AssertionError("unexpected hotbar action, mounted=" + mounted + " swap=" + swap);
            var bar = store.getComponent(rider,InventoryComponent.Hotbar.getComponentType());
            if (mounted ? bar.getActiveItem() != null : bar.getActiveSlot() != 1)
                throw new AssertionError("unexpected hand selection for mounted=" + mounted);
            for (short i = 0; i < 9; i++) {
                var stack = bar.getInventory().getItemStack(i);
                if (stack == null || !stack.getItemId().equals("Rail") || stack.getQuantity() != i+1)
                    throw new AssertionError("modified hotbar slot " + i);
            }
            var packet = action(store,rider);
            if (packet.slot != AnimationSlot.Action
                    || (mounted ? packet.animationId == null || !POSES.contains(packet.animationId) : packet.animationId != null)
                    || !Objects.equals(packet.itemAnimationsId, mounted ? ANIMATIONS : null))
                throw new AssertionError("incorrect local rider Action packet, mounted=" + mounted + " " + packet);
            if (mounted) {
                if (assisted()) customView();
                return;
            }
            if (store.getComponent(rider, MountedComponent.getComponentType()) != null)
                throw new AssertionError("rider did not dismount");
            System.out.println("SMOKE dismounted with unchanged model and skin, Action stopped, camera releases=" + verifyReleases());
        }
    }

    /** Measure both quarter turns at tick resolution. Simulate the interpolated yaw reported by the real client. */
    private final class BendCheck {
        final Ref<EntityStore> cart, rider;
        double rightLag, leftLag, previousYaw, lastTurn = Double.NEGATIVE_INFINITY;
        boolean northStart, east, northEnd;

        BendCheck(Ref<EntityStore> cart, Ref<EntityStore> rider) {
            this.cart = cart;
            this.rider = rider;
        }

        void observe(Store<EntityStore> store) {
            var check = riders.get(rider);
            var body = store.getComponent(cart, TransformComponent.getComponentType());
            double yaw = Math.IEEEremainder(body.getRotation().yaw(),2*Math.PI);
            if (Math.abs(yaw - previousYaw) > .00001) lastTurn = clock.elapsed;
            boolean custom = check.assisted();
            if (!custom && clock.elapsed - lastTurn < .4)
                throw new AssertionError("native view before the turn settled at " + clock.elapsed);
            // Both the native straights and the assisted turns stay in first person.
            double view = custom ? check.customView().rotation.yaw
                    : store.getComponent(rider, HeadRotation.getComponentType()).getRotation().yaw();
            view = Math.IEEEremainder(view,2*Math.PI);
            // A delayed, interpolated Passenger packet rarely matches an exact server yaw step.
            look(rider,(float)(previousYaw*.25+yaw*.75));
            previousYaw = yaw;
            if (view < -Math.PI/2 - .0001 || view > .0001)
                throw new AssertionError("camera overshot S-bend at t=" + clock.elapsed + " yaw=" + view);
            if (!custom && body.getPosition().z() > 17 && Math.abs(yaw) < .02 && Math.abs(view) < .08)
                northStart = true;
            if (custom) {
                if (body.getPosition().x() < 5)
                    rightLag = Math.max(rightLag,view - yaw);
                else
                    leftLag = Math.max(leftLag,yaw - view);
            } else if (Math.abs(yaw + Math.PI/2) < .02 && Math.abs(view + Math.PI/2) < .14)
                east = true;
            if (!custom && east && body.getPosition().z() < 14 && Math.abs(yaw) < .02 && Math.abs(view) < .08)
                northEnd = true;
        }

        void verify() {
            if (riders.get(rider).verifyReleases() != 2)
                throw new AssertionError("expected one camera release after each turn");
            System.out.printf(Locale.ROOT, "SMOKE S-bend north=%s east=%s northEnd=%s lagRight=%.3f lagLeft=%.3f%n",
                    northStart, east, northEnd, rightLag, leftLag);
            if (!northStart || !east || !northEnd || rightLag < .10 || leftLag < .10)
                throw new AssertionError("camera must trail both turns and settle on the new heading");
        }
    }

    private void verifySeats(Store<EntityStore> store) {
        for (var rider : riders.keySet()) {
            var seat = store.getComponent(rider, MountedComponent.getComponentType());
            if (seat == null || seat.getMovementControllerType() != MovementControllerType.Passenger
                    || !"Cart".equals(seat.getAnchorNodeName()))
                problems.add("missing Cart anchor or Passenger controller");
            var check = riders.get(rider);
            if (seat != null && clock.step >= check.mountedStep() + 2) {
                if (seat.getAttachmentOffset().distance(0,24.5f/32,0) > 1e-5)
                    throw new AssertionError("off-centre fallback");
                var body = store.getComponent(seat.getMountedToEntity(), TransformComponent.getComponentType());
                var pos = store.getComponent(rider, TransformComponent.getComponentType()).getPosition();
                // Project the server-side player joint back into the cart's local frame.
                var delta = new Vector3d(pos).sub(body.getPosition()).add(0,45./64,0);
                double yaw = body.getRotation().yaw(), pitch = body.getRotation().pitch();
                double back = delta.x * Math.sin(yaw) + delta.z * Math.cos(yaw);
                if (Math.abs(delta.x * Math.cos(yaw) - delta.z * Math.sin(yaw)) > 1e-5
                        || Math.abs(back * Math.cos(pitch) - delta.y * Math.sin(pitch)) > 1e-5
                        || Math.abs(delta.length() - 24.5/32) > 1e-5)
                    throw new AssertionError("rider off seat by step " + clock.step + " delta=" + delta);
            }
            // Allow three input steps for the local pose packet.
            if (clock.step >= check.mountedStep() + 3)
                check.verifyPacket(store, rider, true);
            if (clock.step == check.mountedStep() + 3)
                System.out.println("SMOKE mounted model=" + check.original().assetId
                        + " Action=" + ANIMATIONS + "/" + check.action(store,rider).animationId);
        }
        store.forEachChunk(ModelComponent.getComponentType(),
                (ArchetypeChunk<EntityStore> chunk, CommandBuffer<EntityStore> _) -> {
                    for (int j = 0; j < chunk.size(); j++) {
                        var model = chunk.getComponent(j, ModelComponent.getComponentType()).getModel();
                        if (model != null && "Pandi_Rail_Coupler".equals(model.getModelAssetId()))
                            problems.add("visible coupling bars");
                    }
                });
    }

    Ref<EntityStore> spawn(Store<EntityStore> s, int z, float yaw) {
        return spawn(s,10,z,yaw);
    }

    Ref<EntityStore> spawn(Store<EntityStore> s, int x, int z, float yaw) {
        var h = EntityStore.REGISTRY.newHolder();
        var m = Model.createRandomScaleModel(ModelAsset.getAssetMap().getAsset("Minecart"));
        h.addComponent(TransformComponent.getComponentType(),
                new TransformComponent(new Vector3d(x + .5, CART_Y, z + .5), new Rotation3f(0, yaw, 0)));
        h.ensureComponent(UUIDComponent.getComponentType());
        h.addComponent(PersistentModel.getComponentType(), new PersistentModel(m.toReference()));
        h.addComponent(ModelComponent.getComponentType(), new ModelComponent(m));
        h.addComponent(BoundingBox.getComponentType(), new BoundingBox(m.getBoundingBox()));
        // Deliberately omit Use so the plugin must restore the interaction for old carts.
        h.ensureComponent(Interactable.getComponentType());
        h.putComponent(MinecartComponent.getComponentType(), new MinecartComponent("Rail_Kart"));
        var cart = s.addEntity(h, AddReason.SPAWN);
        ensureNetworkId(s, cart);
        if (x == 10) carts.put(cart, new CartCheck(z, yaw));
        return cart;
    }

    // Both pose updates and wheel changes require networked entities even without any connected clients.
    private static void ensureNetworkId(Store<EntityStore> store, Ref<EntityStore> entity) {
        if (store.getComponent(entity, NetworkId.getComponentType()) == null)
            store.addComponent(entity, NetworkId.getComponentType(),
                    new NetworkId(store.getExternalData().takeNextNetworkId()));
    }

    /** Both test tracks run along Z. Each body must keep its own yaw, independent of the driver. */
    private final class CartCheck {
        final int startZ;
        final float yaw;
        final Vector3d previous;
        int frame = -1;
        int north, south, stopped;

        CartCheck(int z, float yaw) {
            this.startZ = z;
            this.yaw = yaw;
            this.previous = new Vector3d(10.5, CART_Y, z + .5);
        }

        void observe(Store<EntityStore> store, Ref<EntityStore> car) {
            var transform = store.getComponent(car, TransformComponent.getComponentType());
            var position = transform.getPosition();
            float actualYaw = transform.getRotation().yaw();
            if (!(Math.cos(actualYaw - yaw) > .99999))
                throw new AssertionError("cart at z=" + startZ + " flipped at t=" + clock.elapsed
                        + " expected yaw=" + yaw + " got=" + actualYaw);
            var active = store.getComponent(car, ActiveAnimationComponent.getComponentType());
            String value =
                    active == null ? null : active.getActiveAnimations()[AnimationSlot.Status.ordinal()];
            // The unplayed base pose is valid until the first visible motion.
            if (frame < 0 && value == null && previous.distance(position) < .1)
                return;
            if (value == null || !value.matches("PandiWheel([0-9]|1[0-9]|2[0-3])"))
                throw new AssertionError("cart at z=" + startZ + " missing wheel status " + value);
            var model = store.getComponent(car, ModelComponent.getComponentType()).getModel();
            if (!model.getAnimationSetMap().containsKey(value))
                problems.add("unregistered wheel status " + value);
            int next = Integer.parseInt(value.substring("PandiWheel".length()));
            if (frame >= 0) {
                double dz = position.z - previous.z;
                // A north-facing body decrements going north. A south-facing one does the opposite.
                // Use the 3D distance on a grade. Each rounded endpoint can contribute half a frame.
                double circumference = Math.PI * (8.0 / 64) * model.getScale();
                double delta = Math.copySign(previous.distance(position), dz * Math.cos(yaw));
                double expected = 24 * delta / circumference;
                double error = Math.IEEEremainder(next - frame - expected, 24);
                if (!(Math.abs(error) <= 1.00001) || (dz == 0 && next != frame))
                    throw new AssertionError("cart at z=" + startZ + " wheel phase at t=" + clock.elapsed
                            + " yaw=" + yaw + " dz=" + dz + " expected delta=" + expected
                            + " got=" + frame + " -> " + next);
                if (dz == 0)
                    stopped++;
                // Count only non-ambiguous signed changes, excluding half-turns and wrap aliasing.
                if (Math.abs(expected) > 1 && Math.abs(expected) < 11) {
                    if (dz < 0) north++;
                    if (dz > 0) south++;
                }
            }
            frame = next;
            previous.set(position);
        }

        void check(boolean travelsNorth, boolean stopsAfterMotion) {
            System.out.println("SMOKE cart z=" + startZ + " fixed yaw=" + yaw + " wheel checks north="
                    + north + " south=" + south + " stopped=" + stopped);
            if (south < 2 || (travelsNorth && north < 2) || (stopsAfterMotion && stopped < 2))
                problems.add("insufficient wheel checks for cart at z=" + startZ);
        }
    }

    /** Only the migration fixture uses old block IDs. All new rails start straight with rotation zero. */
    private static final class Layout {
        private static final int N = 1, E = 2, S = 4, W = 8;
        private static final String STATE = "*Rail_State_Definitions_";
        private final BlockSection blocks, adjacent;
        private final boolean graded;
        private final int ground = BlockType.getAssetMap().getIndex("Rock_Stone");
        private final int rail = BlockType.getAssetMap().getIndex("Rail");
        private int ticks;

        Layout(BlockSection blocks, BlockSection adjacent, boolean graded) {
            this.adjacent = adjacent;
            this.blocks = blocks;
            this.graded = graded;
            // A straight run of five single-block steps for the driving test.
            for (int z = 3; z <= 28; z++)
                place(10, TRACK_Y + (graded ? Math.clamp(z - 10, 0, 5) : 0), z);
            if (!graded) return;
            checkItems();
            // Allow a full second at top speed for the first turn to settle before the second.
            for (int z=16; z<=21; z++) place(1,TRACK_Y,z);
            for (int x=2; x<7; x++) place(x,TRACK_Y,16);
            for (int z=11; z<=16; z++) place(7,TRACK_Y,z);
            // Separate third-person route with two bends and a two-block climb.
            for (int z=24; z<=28; z++) place(13,TRACK_Y,z);
            for (int x=14; x<17; x++) place(x,TRACK_Y,24);
            for (int z=18; z<=24; z++) place(17,TRACK_Y + Math.clamp(22-z,0,2),z);
            // Ascend at the boundary between two 32-block sections.
            for (int x=29; x<=34; x++) place(x, TRACK_Y + (x>=32 ? 1 : 0), 25);
            // The western corner at (21,6) has a straight segment to the south and another to the east.
            for (int x = 21; x <= 26; x++) place(x, TRACK_Y, 6);
            for (int z = 7; z <= 10; z++) {
                place(21, TRACK_Y, z);
                place(26, TRACK_Y, z);
            }
            // One raised plateau. The ramps at x=20 and x=25 must face opposite ways.
            for (int x = 18; x <= 27; x++) place(x, TRACK_Y + (x >= 21 && x <= 24 ? 1 : 0), 15);
            // Simulate loading an old world with three stale special pieces inside a straight.
            for (int x = 19; x <= 25; x++) place(x, TRACK_Y, 20);
            int x = 21;
            for (String id : List.of("Pandi_Rail_Slope", "Pandi_Rail_Switch", "Pandi_Rail_Buffer")) {
                var old = BlockType.getAssetMap().getAsset(id);
                if (old == null || old.isUnknown()) throw new AssertionError("missing legacy block " + id);
                blocks.set(x++, TRACK_Y, 20, BlockType.getAssetMap().getIndex(id), 0, 0);
            }
        }

        private void place(int x, int y, int z) {
            var blocks = x < 32 ? this.blocks : adjacent;
            blocks.set(x, y - 1, z, ground, 0, 0);
            blocks.set(x, y, z, rail, 0, 0);
        }

        private static void checkItems() {
            for (String id : List.of("Rail", STATE + "Corner_Left", STATE + "Corner_Right", STATE + "Slope",
                    STATE + "T", STATE + "Cross", STATE + "Buffer", STATE + "SlopeBuffer",
                    "Pandi_Rail_Slope", "Pandi_Rail_Switch", "Pandi_Rail_Buffer")) {
                var type = BlockType.getAssetMap().getAsset(id);
                if (type == null || type.isUnknown() || type.getGathering() == null
                        || type.getGathering().getBreaking() == null)
                    throw new AssertionError("missing breakable rail " + id);
                var breaking = type.getGathering().getBreaking();
                var drops = BlockHarvestUtils.getDrops(type, breaking.getQuantity(),
                        breaking.getItemId(), breaking.getDropListId());
                if (drops.size() != 1 || !"Rail".equals(drops.getFirst().getItemId())
                        || drops.getFirst().getQuantity() != 1)
                    throw new AssertionError(id + " should drop one Rail, got " + drops);
            }
            Item.getAssetMap().getAssetMap().forEach((id, item) -> {
                if (!id.startsWith("Pandi_Rail_")) return;
                var categories = item.getCategories();
                var network = item.toPacket().categories;
                if (item.hasRecipesToGenerate() || (categories != null && categories.length > 0)
                        || (network != null && network.length > 0))
                    throw new AssertionError("legacy rail still craftable or categorized: " + id);
            });
            int railRecipes = 0;
            for (var recipe : CraftingRecipe.getAssetMap().getAssetMap().values()) {
                if (recipe.getOutputs() == null) continue;
                for (var output : recipe.getOutputs()) {
                    if ("Rail".equals(output.getItemId())) railRecipes++;
                    if (output.getItemId() != null && output.getItemId().startsWith("Pandi_Rail_"))
                        throw new AssertionError("legacy output in recipe " + recipe.getId());
                }
            }
            if (railRecipes != 1) throw new AssertionError("expected one Rail recipe, got " + railRecipes);
            System.out.println("SMOKE all rail states drop one Rail, no legacy categories or recipes");
        }

        // Give the resolver a full five ticks plus one for observation after each edit.
        boolean ready() {
            switch (++ticks) {
                case 6 -> {
                    expect(10, TRACK_Y, 3, "Buffer", S);
                    expect(10, TRACK_Y, 5, "Rail", N | S);
                    expect(10, TRACK_Y + (graded ? 5 : 0), 28, "Buffer", N);
                    if (!graded) return true;
                    for (int z = 10; z < 15; z++) expect(10, TRACK_Y + z - 10, z, "Slope", S);
                    expect(13, TRACK_Y, 24, "Corner", S | E);
                    expect(17, TRACK_Y, 24, "Corner", W | N);
                    expect(17, TRACK_Y, 22, "Slope", N);
                    expect(17, TRACK_Y + 1, 21, "Slope", N);
                    expect(21, TRACK_Y, 6, "Corner", S | E);
                    expect(26, TRACK_Y, 6, "Corner", S | W);
                    expect(21, TRACK_Y, 7, "Rail", N | S);
                    expect(20, TRACK_Y, 15, "Slope", E);
                    expect(22, TRACK_Y + 1, 15, "Rail", E | W);
                    expect(25, TRACK_Y, 15, "Slope", W);
                    for (int x = 21; x <= 23; x++) expect(x, TRACK_Y, 20, "Rail", E | W);
                    expect(31, TRACK_Y, 25, "Slope", E);
                    expect(32, TRACK_Y + 1, 25, "Rail", E | W);
                    adjacent.set(32, TRACK_Y + 1, 25, BlockType.EMPTY_ID, 0, 0);
                    blocks.set(21, TRACK_Y, 7, BlockType.EMPTY_ID, 0, 0);
                    // Open the lower end of the eastbound ramp while keeping its upper rail.
                    blocks.set(19, TRACK_Y, 15, BlockType.EMPTY_ID, 0, 0);
                }
                case 12 -> {
                    if (blocks.get(21, TRACK_Y, 7) != BlockType.EMPTY_ID)
                        throw new AssertionError("removed rail reappeared");
                    expect(21, TRACK_Y, 6, "Buffer", E);
                    expect(21, TRACK_Y, 8, "Buffer", S);
                    expect(20, TRACK_Y, 15, "SlopeBuffer", E);
                    expect(31, TRACK_Y, 25, "Buffer", W);
                    expect(33, TRACK_Y + 1, 25, "Buffer", E);
                    place(32, TRACK_Y + 1, 25);
                    place(21, TRACK_Y, 7);
                    place(19, TRACK_Y, 15);
                }
                case 18 -> {
                    expect(31, TRACK_Y, 25, "Slope", E);
                    expect(32, TRACK_Y + 1, 25, "Rail", E | W);
                    System.out.println("SMOKE cross-section ramp, removal and reconnection");
                    expect(21, TRACK_Y, 6, "Corner", S | E);
                    expect(21, TRACK_Y, 7, "Rail", N | S);
                    expect(21, TRACK_Y, 8, "Rail", N | S);
                    expect(20, TRACK_Y, 15, "Slope", E);
                    place(20, TRACK_Y, 6);
                    place(19, TRACK_Y, 6);
                }
                case 24 -> {
                    expect(21, TRACK_Y, 6, "T", S);
                    for (int z = 3; z <= 5; z++) place(21, TRACK_Y, z);
                }
                case 30 -> {
                    expect(21, TRACK_Y, 6, "Cross", N | E | S | W);
                    expect(21, TRACK_Y, 5, "Rail", N | S);
                    expect(21, TRACK_Y, 7, "Rail", N | S);
                    expect(20, TRACK_Y, 6, "Rail", E | W);
                    expect(22, TRACK_Y, 6, "Rail", E | W);
                    blocks.set(21, TRACK_Y, 5, BlockType.EMPTY_ID, 0, 0);
                    blocks.set(21, TRACK_Y, 7, BlockType.EMPTY_ID, 0, 0);
                    blocks.set(22, TRACK_Y, 6, BlockType.EMPTY_ID, 0, 0);
                }
                case 36 -> {
                    expect(21, TRACK_Y, 6, "Buffer", W);
                    blocks.set(20, TRACK_Y, 6, BlockType.EMPTY_ID, 0, 0);
                }
                case 42 -> {
                    // With no neighbours the tile becomes the ordinary inventory rail again.
                    expect(21, TRACK_Y, 6, "Rail", E | W);
                    System.out.println("SMOKE no carts: grades, old rails, corners, gap, buffers, reconnect, T, cross, isolated");
                    return true;
                }
            }
            return false;
        }

        // For T check the stem, for a buffer the open end, for a slope the raised end.
        private void expect(int x, int y, int z, String shape, int expected) {
            var blocks = x < 32 ? this.blocks : adjacent;
            var type = BlockType.getAssetMap().getAsset(blocks.get(x, y, z));
            String id = type.getId();
            String where = " at " + x + "," + y + "," + z;
            String model = type.getCustomModel();
            String tiles = "Blocks/Tinkering/Rails/Rail";
            boolean matches = switch (shape) {
                case "Rail" -> (tiles + ".blockymodel").equals(model);
                case "Corner" -> (tiles + "_Corner_Left.blockymodel").equals(model)
                        || (tiles + "_Corner_Right.blockymodel").equals(model);
                case "Buffer", "SlopeBuffer" -> ("Blocks/PandiRailway/" + shape + ".blockymodel").equals(model);
                default -> (tiles + "_" + shape + ".blockymodel").equals(model);
            };
            var config = type.getRailConfig(blocks.getRotationIndex(x, y, z));
            if (!matches || !(id.equals("Rail") || id.startsWith(STATE))
                    || config == null || config.points == null || config.points.length < 2)
                throw new AssertionError("expected " + shape + where + ", got " + id + " " + model);
            var first = config.points[0].point;
            var last = config.points[config.points.length - 1].point;
            int actual = switch (shape) {
                case "Buffer", "T" -> direction(last);
                case "Slope", "SlopeBuffer" -> first.y() > 1 ? direction(first) : last.y() > 1 ? direction(last) : 0;
                // The cross uses ordinary straight control points in 0.8.3.
                case "Cross" -> N | E | S | W;
                default -> direction(first) | direction(last);
            };
            if (actual != expected)
                throw new AssertionError(shape + where + " expected direction mask " + expected + ", got " + actual);
        }

        private static int direction(Vector3fc p) {
            if (Math.abs(p.x() - .5) > Math.abs(p.z() - .5)) return p.x() > .5 ? E : W;
            return p.z() > .5 ? S : N;
        }
    }

    /** Simulated riders aren't in PlayerSpatialSystem. Test cadence in Tests.rollingSounds. */
    private static final class TrainAudioCheck {
        private final Map<Integer, String> events = new HashMap<>();

        TrainAudioCheck() {
            var assets = SoundEvent.getAssetMap();
            for (String old : List.of("Slow", "Medium", "Fast"))
                if (assets.getAsset("SFX_Pandi_Rail_" + old) != null)
                    throw new AssertionError("obsolete rolling loop still registered: " + old);
            for (String name : List.of("Roll", "Pull", "Brake", "Impact")) {
                String id = "SFX_Pandi_Rail_" + name;
                int index = assets.getIndexOrDefault(id, 0);
                var sound = assets.getAsset(id);
                if (index <= 0 || sound == null || sound.getLayers() == null || sound.getLayers().length != 1
                        || sound.getMaxDistance() <= 0 || sound.getSpatialBlend() <= 0 || events.put(index, name) != null)
                    throw new AssertionError("invalid spatial sound " + id);
                var layer = sound.getLayers()[0];
                var files = layer.getFiles();
                if (layer.isLooping() || files == null || files.length == 0)
                    throw new AssertionError("expected finite sound clips for " + id);
                if (name.equals("Impact") && (files.length != 1 || !"Sounds/PandiRailway/Impact.ogg".equals(files[0])))
                    throw new AssertionError("missing buffer impact");
                if (name.equals("Roll")) {
                    if (layer.getRoundRobinHistorySize() < 1 || layer.getRoundRobinHistorySize() >= files.length)
                        throw new AssertionError("invalid rolling clip rotation");
                    for (String file : files)
                        if (!file.startsWith("Sounds/PandiRailway/Roll/") || !file.endsWith(".ogg"))
                            throw new AssertionError("expected a short roll segment, got " + file);
                }
            }
        }

        void observe(Store<EntityStore> store, List<Ref<EntityStore>> cars, int step) {
            for (var car : cars) {
                var audio = store.getComponent(car, AudioComponent.getComponentType());
                if (audio == null) continue;
                for (int id : audio.getSoundEventIds()) {
                    String sound = events.get(id);
                    if (sound != null)
                        throw new AssertionError("persistent train audio " + sound + " at step " + step);
                }
            }
            if (step == 105)
                System.out.println("SMOKE audio spatial one-shots registered, no persistent sounds on carts");
        }
    }

    /** Start north, release W at speed, couple to a parked third car, then reverse all three. */
    IntConsumer coupling(Store<EntityStore> store) {
        var c1 = spawn(store, 21, NORTH);
        var c2 = spawn(store, 22, NORTH);
        var c3 = spawn(store, 7, SOUTH);
        var cars = List.of(c1, c2, c3);
        var audio = new TrainAudioCheck();
        var prev = new double[] {21.5, 22.5, 7.5};
        var times = new double[110];
        var pos = new double[110];
        // Board facing opposite the cart. Only turn north once seated.
        var rider = mount(store, c1, 21, SOUTH);
        var inputHolder = new Player();
        return step -> {
            if (step == 3) {
                var head = store.getComponent(rider, HeadRotation.getComponentType()).getRotation().yaw();
                if (!(Math.cos(head) < -.99))
                    problems.add("missing south look at boarding");
                look(rider, NORTH);
            }
            if (step == 4 && TWO)
                mount(store, c2, 22, NORTH);
            // Look sideways from each parked pose and again at speed. Only the camera should turn.
            if (step == 17) look(rider,SOUTH);
            if (step == 27) look(rider,NORTH);
            if (step == 10 || step == 20 || step == 45) {
                String expected = step == 20 ? REVERSE : KNEEL;
                if (!expected.equals(riders.get(rider).action(store,rider).animationId))
                    throw new AssertionError("wrong pose before sideways look at step " + step);
                look(rider, (float)(step == 20 ? -Math.PI/2 : Math.PI/2), -.25f);
            }
            if (step == 13 || step == 23 || step == 48) {
                var check = riders.get(rider);
                double expectedYaw = step == 23 ? -Math.PI/2 : Math.PI/2;
                check.nativeLook(store,rider,expectedYaw,-.25);
                String expected = step == 23 ? REVERSE : KNEEL;
                if (!expected.equals(check.action(store,rider).animationId))
                    throw new AssertionError("body facing during native look at step " + step);
                System.out.printf(Locale.ROOT,"SMOKE native free look step=%d body=%s yaw=%.3f pitch=-0.25%n",
                        step,expected,expectedYaw);
                look(rider, step == 23 ? SOUTH : NORTH);
            }
            var p1 = store.getComponent(c1, TransformComponent.getComponentType()).getPosition();
            var p2 = store.getComponent(c2, TransformComponent.getComponentType()).getPosition();
            var p3 = store.getComponent(c3, TransformComponent.getComponentType()).getPosition();
            audio.observe(store, cars, step);
            for (var c : cars) {
                var interaction = store.getComponent(c, Interactions.getComponentType());
                var use = interaction == null ? null : interaction.getInteractionId(InteractionType.Use);
                if (step == 1)
                    System.out.println("SMOKE first tick use=" + use);
                if (!"***Rail_Kart_Interactions_Secondary_Interactions_0_CartInteractions_Use".equals(use))
                    problems.add("Use not set");
            }
            if (riders.size() != (TWO ? 2 : 1) && step > 5)
                problems.add("wrong rider count");
            double gap = p1.z - p3.z;
            double spacing = p2.z - p1.z;
            times[step] = clock.elapsed;
            pos[step] = p1.z;
            String phase = step <= 35 ? "WAIT"
                    : step <= 58      ? "W_HELD"
                    : step <= 68      ? "COAST"
                    : step <= 76      ? "APPROACH"
                    : step <= 86      ? "COUPLED_STOP"
                    : step <= 99      ? "S_HELD"
                    : step <= 105     ? "S_RELEASED"
                                      : "W_BRAKE";
            double d1 = p1.z - prev[0], d2 = p2.z - prev[1], d3 = p3.z - prev[2];
            double dt = times[step] - times[step - 1];
            double speed = dt > 0 ? -d1 / dt : 0;
            if (Math.abs(spacing - 1.0) > .001 || Math.abs(d1 - d2) > .001)
                problems.add("broken original pair step " + step);
            if (gap < 1 - .001)
                problems.add("overlap step " + step);
            if (step <= 68 && Math.abs(p3.z - 7.5) > .001)
                problems.add("third moved before arrival step " + step);
            if (step <= 35 && Math.abs(21.5 - p1.z) > 1e-5)
                problems.add("uncommanded motion");
            if (step >= 59 && step <= 68 && dt > 0 && speed < 3)
                problems.add("lost momentum after W release step " + step);
            if (step == 68) {
                // At 2.5 b/s² acceleration, a 2.3 s press reaches 5 b/s and travels ~6.5 b.
                // Compare measured slopes using the actual simulation-time midpoints.
                double accel = acceleration(times, pos, 36, 43, 46, 53);
                double release = forwardSpeed(times, pos, 56, 58);
                double early = forwardSpeed(times, pos, 58, 63), late = forwardSpeed(times, pos, 63, 68);
                double coast = acceleration(times, pos, 58, 63, 63, 68);
                System.out.printf(Locale.ROOT,
                        "SMOKE W duration=%.4f s accel=%.4f speedBeforeRelease=%.4f coastFirst=%.4f "
                        + "coastSecond=%.4f coastAcceleration=%.4f coastDistance=%.4f%n",
                        times[58] - times[35], accel, release, early, late, coast, pos[58] - pos[68]);
                if (!(Math.abs(accel - 2.5) < .15 && Math.abs(release - 5) < .10))
                    problems.add("wrong W acceleration or top speed");
                if (!(release > early && early > late && Math.abs(coast + .65) < .12 && late > 4.1))
                    problems.add("wrong deceleration after W release");
                if (Math.abs(times[58] - times[35] - 2.3) > .12)
                    problems.add("W interval timing");
            }
            if (step >= 77 && step <= 86) {
                if (Math.abs(gap - 1) > .001)
                    problems.add("third not coupled step " + step);
                if (Math.abs(d1) + Math.abs(d2) + Math.abs(d3) > .0001)
                    problems.add("not stationary after coupling step " + step);
            }
            if (step >= 87) {
                if (Math.abs(d1 - d3) > .001 || Math.abs(gap - 1) > .001)
                    problems.add("third did not follow in reverse step " + step);
                if (step <= 105 && dt > 0 && d1 <= 0)
                    problems.add("no reverse motion step " + step);
            }
            if (step == 99 && pos[99] - pos[86] < 1.5)
                problems.add("insufficient reverse motion");
            if (step == 109) {
                for (var check : riders.values()) check.untouched();
                carts.get(c1).check(true, true);
                carts.get(c2).check(true, true);
                // The coupled south-facing car only starts moving when S is pressed.
                carts.get(c3).check(false, false);
                // Forward input opposes existing reverse velocity. Stop sampling before direction reversal.
                double brake = acceleration(times, pos, 105, 107, 107, 109);
                System.out.printf(Locale.ROOT, "SMOKE reverseDistance=%.4f brakeAcceleration=%.4f%n",
                        pos[105] - pos[86], brake);
                if (!(Math.abs(brake - 6) < .5))
                    problems.add("wrong active brake acceleration");
            }
            if (step % 2 == 0 || step == 35 || step == 77 || step == 99 || step == 105 || step >= 107)
                System.out.printf(Locale.ROOT,
                        "SMOKE %s t=%.3f z1=%.5f z2=%.5f z3=%.5f d12=%.5f d13=%.5f forwardSpeed=%+.5f "
                        + "riders=%d%n",
                        phase, times[step], p1.z, p2.z, p3.z, spacing, gap, speed, riders.size());
            prev[0] = p1.z;
            prev[1] = p2.z;
            prev[2] = p3.z;
            if (step == 35)
                key(rider, inputHolder, "Forward", true);
            if (step == 58)
                key(rider, inputHolder, "Forward", false);
            if (step == 86)
                key(rider, inputHolder, "Back", true);
            if (step == 99)
                key(rider, inputHolder, "Back", false);
            if (step == 105)
                key(rider, inputHolder, "Forward", true);
            if (step == 109)
                key(rider, inputHolder, "Forward", false);
        };
    }
    static double acceleration(double[] t, double[] z, int a, int b, int c, int d) {
        return 2 * (forwardSpeed(t, z, c, d) - forwardSpeed(t, z, a, b)) / (t[c] + t[d] - t[a] - t[b]);
    }
    static double forwardSpeed(double[] times, double[] pos, int a, int b) {
        return (pos[a] - pos[b]) / (times[b] - times[a]);
    }
    void key(Ref<EntityStore> ref, Player holder, String name, boolean down) {
        var playerRef = ref.getStore().getComponent(ref, PlayerRef.getComponentType());
        String id = "Pandi_Rail_" + name;
        var definition = InputActionDefinition.getAssetMap().getAsset(id);
        if (definition == null || definition.isUnknown())
            throw new AssertionError("unknown input " + id);
        if ("View".equals(name) && definition.getScancode() != InputKey.V)
            throw new AssertionError("expected V for " + id);
        id = definition.getId();
        if (down)
            dispatch(PlayerInputActionEvent.Started.class,
                    new PlayerInputActionEvent.Started(ref, holder, playerRef, id));
        else
            dispatch(PlayerInputActionEvent.Completed.class,
                    new PlayerInputActionEvent.Completed(ref, holder, playerRef, id));
    }
    <E extends PlayerInputActionEvent> void dispatch(Class<E> eventClass, E event) {
        IEventDispatcher<E, E> dispatcher =
                HytaleServer.get().getEventBus().dispatchFor(eventClass, event.getActionId());
        if (!dispatcher.hasListener())
            throw new AssertionError("no event listener " + event.getActionId());
        dispatcher.dispatch(event);
        System.out.println("SMOKE dispatched " + event.getActionId() + " " + event.getTrigger());
    }
    Ref<EntityStore> mount(Store<EntityStore> store, Ref<EntityStore> cart, int z, float yaw) {
        return mount(store,cart,z,yaw,null);
    }

    Ref<EntityStore> mount(Store<EntityStore> store, Ref<EntityStore> cart, int z, float yaw, Player switchBeforeMount) {
        var h = EntityStore.REGISTRY.newHolder();
        h.ensureComponent(UUIDComponent.getComponentType());
        var base = Model.createUnitScaleModel(ModelAsset.getAssetMap().getAsset("Player"));
        var outfit = Arrays.copyOf(base.getAttachments(), base.getAttachments().length + 1);
        outfit[outfit.length - 1] = new ModelAttachment("Cosmetics/Pants/Pants_Slim.blockymodel",
                "Cosmetics/Pants/Pants_Slim_Textures/Jean_Ultrafaded_Greyscale.png",
                "Jean_Generic", riders.isEmpty() ? "Blue" : "BluePastel", 1);
        var model = base.withAttachments(outfit, base.getConditionalAttachmentIds());
        var modelComponent = new ModelComponent(model);
        // Generate a repeatable, fully populated skin without reading any player's profile.
        var skin = new PlayerSkinComponent(CosmeticsModule.get().generateRandomSkin(new Random(z)));
        h.addComponent(ModelComponent.getComponentType(), modelComponent);
        h.addComponent(PlayerSkinComponent.getComponentType(), skin);
        h.addComponent(TransformComponent.getComponentType(),
                new TransformComponent(new Vector3d(store.getComponent(cart, TransformComponent.getComponentType()).getPosition()),
                        new Rotation3f(0, yaw, 0)));
        h.addComponent(HeadRotation.getComponentType(), new HeadRotation(new Rotation3f(0, yaw, 0)));
        // Capture outgoing Action and camera packets without a live client.
        var updates = new ArrayList<PlayAnimation>();
        var views = new ArrayList<SetServerCamera>();
        var player = new PlayerRef(h, UUID.randomUUID(), "SimRail" + z,
                "en-US", new com.hypixel.hytale.server.core.io.PacketHandler(null, null) {
                    public String getIdentifier() {
                        return "smoke";
                    }
                    public void accept(com.hypixel.hytale.protocol.ToServerPacket p) {}
                    public void writeNoCache(ToClientPacket p) { writePacket(p, false); }
                    public void write(ToClientPacket p) { writePacket(p, true); }
                    public boolean writePacket(ToClientPacket p, boolean cache) {
                        if (p instanceof PlayAnimation animation && animation.slot == AnimationSlot.Action)
                            updates.add(animation.clone());
                        if (p instanceof SetServerCamera camera)
                            views.add(camera.clone());
                        if (p instanceof CameraShakeEffect)
                            problems.add("unexpected camera shake while riding");
                        return true;
                    }
                }, new ChunkTracker());
        h.ensureComponent(PlayerInput.getComponentType());
        var items = new SimpleItemContainer((short)9);
        for (short i = 0; i < 9; i++) items.setItemStackForSlot(i,new ItemStack("Rail",i+1));
        h.addComponent(InventoryComponent.Hotbar.getComponentType(),new InventoryComponent.Hotbar(items,(byte)1));
        var rider = store.addEntity(h, AddReason.SPAWN);
        ensureNetworkId(store, rider);
        player.addedToStore(rider);
        var check = new RiderCheck(clock.step, modelComponent, skin,
                model.toPacket().clone(), skin.getPlayerSkin().clone(), updates, views, switchBeforeMount != null);
        riders.put(rider, check);
        store.addComponent(rider, PlayerRef.getComponentType(), player);
        if (switchBeforeMount != null) {
            // A lock owned by the game mode must survive the entire ride.
            store.addComponent(rider,PreventInventoryAccess.getComponentType(),PreventInventoryAccess.INSTANCE);
            store.putComponent(rider,Interactions.getComponentType(),
                    new Interactions(Map.of(InteractionType.SwapFrom,"Block_Primary")));
            key(rider,switchBeforeMount,"View",true);
            key(rider,switchBeforeMount,"View",false);
            check.untouched();
        }
        store.addComponent(rider, MountedComponent.getComponentType(),
                MountedComponent.forEntity(
                        cart, 0, "Mount-Attachment", new Vector3f(), MovementControllerType.Minecart));
        var swap = new InventoryActiveSlotRequestEvent(InventoryComponent.HOTBAR_SECTION_ID,1,(byte)2,false);
        store.invoke(rider,swap);
        if (!swap.isCancelled()) throw new AssertionError("allowed inventory change while seated");
        check.verifyAppearance(store, rider);
        return rider;
    }

    void look(Ref<EntityStore> rider, float yaw) {
        look(rider, yaw, 0);
    }

    void look(Ref<EntityStore> rider, float yaw, float pitch) {
        // Use the same input queue that GamePacketHandler fills for the Passenger controller.
        var head = new com.hypixel.hytale.protocol.Direction(yaw,pitch,0);
        rider.getStore()
                .getComponent(rider, PlayerInput.getComponentType())
                .queue(new PlayerInput.SetHead(head));
    }
    /** Opposite-facing carts. W uses the current view at rest and keeps its direction while rolling. */
    IntConsumer seat(Store<EntityStore> store) {
        var c1 = spawn(store, 5, NORTH);
        var c2 = spawn(store, 4, SOUTH);
        var rider = mount(store, c1, 5, NORTH);
        var driver = riders.get(rider);
        var bend = spawn(store,1,20,NORTH);
        var otherDriver = new Player();
        var outside = spawn(store,13,27,NORTH);
        var outsideDriver = new Player();
        var outsideRider = mount(store,outside,27,NORTH,outsideDriver);

        var holder = new Player();
        var times = new double[SEAT_END + 1];
        var z1 = new double[SEAT_END + 1];
        var z2 = new double[SEAT_END + 1];
        var gaps = new ArrayList<Double>();
        return step -> {
            if (step == 4 && TWO)
                mount(store, c2, 4, SOUTH);
            var passenger = TWO && step > 4
                    ? store.getComponent(c2, MountedByComponent.getComponentType()).getPassengers().iterator().next()
                    : null;
            // V before mounting must also keep native third person through both bends and the climb.
            riders.get(outsideRider).untouched();
            if (step >= 10 && step <= 61)
                look(outsideRider,store.getComponent(outside,TransformComponent.getComponentType()).getRotation().yaw());
            if (step == 10 || step == 61)
                key(outsideRider,outsideDriver,"Forward",step == 10);
            if (step == 61) {
                var end = store.getComponent(outside,TransformComponent.getComponentType()).getPosition();
                if (end.distance(17.5,CART_Y+2,18.5) > .01)
                    throw new AssertionError("third-person rider missed the upper buffer: " + end);
                System.out.println("SMOKE V before mount: two turns and climb without camera packets");
            }
            // Both native V toggles, parked and rolling, must leave the camera alone.
            if (step <= 27) {
                driver.untouched();
                if (passenger != null) riders.get(passenger).untouched();
            }
            if (step == 3 || step == 8 || step == 15 || step == 20)
                key(rider, holder, "View", true);
            if (step == 4 || step == 9 || step == 16 || step == 21)
                key(rider, holder, "View", false);
            if (step == 8)
                bendView = new BendCheck(bend,mount(store,bend,20,NORTH));
            if (step == 10 || step == 61)
                key(bendView.rider,otherDriver,"Forward",step == 10);
            if (step == 15) riders.get(bendView.rider).untouched();
            if (step == 61) {
                if (store.getComponent(bend,TransformComponent.getComponentType())
                        .getPosition().distance(7.5,CART_Y,11.5) > .01)
                    throw new AssertionError("camera cart missed end of S-bend");
                bendView.verify();
                bendView = null;
            }
            var cart = store.getComponent(c1, TransformComponent.getComponentType());
            var p1 = cart.getPosition();
            var p2 = store.getComponent(c2, TransformComponent.getComponentType()).getPosition();
            var head = store.getComponent(rider, HeadRotation.getComponentType()).getRotation().yaw();
            var yaw = cart.getRotation().yaw();
            times[step] = clock.elapsed;
            z1[step] = p1.z;
            z2[step] = p2.z;
            if (step == 5) {
                if (Math.cos(yaw) < .99 || Math.cos(head) < .99)
                    problems.add("initial pose not north");
                if (!KNEEL.equals(driver.action(store,rider).animationId))
                    throw new AssertionError("forward-facing rider did not kneel forward");
            }
            // Turn after the second native V toggle.
            if (step == 9) look(rider, SOUTH);
            // Turn around before departure. Once rolling, only the view follows the head.
            if (step >= 11 && step <= 52 && !REVERSE.equals(driver.action(store,rider).animationId))
                throw new AssertionError("expected rear-facing kneel at step " + step);
            if (step <= 12 && Math.abs(p1.z - 5.5) > .001)
                problems.add("movement before W");
            if (step == 12) {
                if (Math.cos(head) > -.99)
                    problems.add("missing south look at start");
                key(rider, holder, "Forward", true);
            }
            if (step == 22) {
                if (p1.z < 6.2)
                    problems.add("W did not travel south");
                look(rider, NORTH);
            }
            // Look back and briefly release W. Both speed samples are on the lower plateau.
            if (step == 24)
                key(rider, holder, "Forward", false);
            if (step == 27)
                key(rider, holder, "Forward", true);
            if (step == 30) {
                double coast = -forwardSpeed(times, z1, 24, 27);
                double resumed = -forwardSpeed(times, z1, 27, 30);
                System.out.printf(Locale.ROOT, "SMOKE looking north, south speed coast=%.3f W=%.3f%n",
                        coast, resumed);
                if (!(coast > 2 && resumed > coast + .1))
                    problems.add("W did not resume accelerating south while rolling");
            }
            if (step >= 25 && step <= 52) {
                double expected = step == 43 || step == 44 ? .25 : NORTH;
                if (Math.cos(head-expected) < .999)
                    problems.add("north look not received while moving");
                if (z1[step] + 1e-5 < z1[step - 1])
                    problems.add("turned around after head movement");
            }
            double gap = p1.distance(p2);
            if (p1.z > 10.05 && p1.z < 14.95 && p2.z > 10.05 && p2.z < 14.95) {
                gaps.add(gap);
                if (Math.abs(gap - 1) > .005)
                    problems.add("incline spacing");
                if (Math.abs(p1.y - CART_Y - (p1.z - 10)) > .005
                        || Math.abs(p2.y - CART_Y - (p2.z - 10)) > .005)
                    problems.add("cart left incline");
            }
            // Each rider sees the slope in both directions. Wait for pitch to settle after looking around.
            if (step == 42 || step == 158) {
                if (!(p1.z > 10 && p1.z < 15 && p2.z > 10 && p2.z < 15))
                    throw new AssertionError("expected both seats on the grade at step " + step);
                driver.slope(step == 158);
                if (TWO) riders.get(passenger).slope(step == 42);
                if (step == 42) look(rider,.25f,-.1f);
            }
            if (step == 44) {
                // The same native SetHead input must also reach the assisted slope camera.
                var rotation = driver.customView().rotation;
                if (Math.abs(rotation.yaw-.25) > .01 || Math.abs(rotation.pitch+.73) > .07)
                    throw new AssertionError("lost free look on the slope: " + rotation);
                look(rider,NORTH);
            }
            if (step == 52) {
                if (p1.z < 16 || Math.abs(p1.y - (CART_Y + 5)) > .01 || Math.abs(p2.y - (CART_Y + 5)) > .01)
                    problems.add("did not climb 5 blocks");
                if (gaps.size() < 4)
                    problems.add("too few grade samples");
                key(rider, holder, "Forward", false);
                key(rider, holder, "Back", true);
            }
            if (step == 70) {
                if (driver.verifyReleases() != 1 || (TWO && riders.get(passenger).verifyReleases() != 1))
                    throw new AssertionError("native camera did not return after the climb");
                key(rider, holder, "Back", false);
                double before = -forwardSpeed(times, z1, 48, 52), early = -forwardSpeed(times, z1, 52, 55),
                       late = -forwardSpeed(times, z1, 55, 58), reverse = -forwardSpeed(times, z1, 65, 70);
                System.out.printf(Locale.ROOT,
                        "SMOKE beforeS=%.3f earlyS=%.3f lateS=%.3f reverse=%.3f slopeGap=%s%n", before, early,
                        late, reverse, gaps.stream().mapToDouble(Double::doubleValue).summaryStatistics());
                if (!(before > early && early > late && late > 0 && reverse < 0))
                    problems.add("S failed to brake then reverse");
            }
            // Coast to a complete stop twice. Check both bodies stay still before each restart.
            if ((step >= 115 && step <= 118) || (step >= 149 && step <= 153)) {
                if (Math.abs(z1[step] - z1[step - 1]) > 1e-6 || Math.abs(z2[step] - z2[step - 1]) > 1e-6)
                    problems.add("train did not settle before restart");
            }
            if (step == 118) {
                // S recently moved north. W must now use north instead of its old south direction.
                if (!(Math.cos(head) > .99 && z1[70] - p1.z > 2))
                    problems.add("missing north look or coast before restart");
                key(rider, holder, "Forward", true);
            }
            if (step == 123) {
                key(rider, holder, "Forward", false);
                if (!(z1[118] - p1.z > .1 && z2[118] - p2.z > .1))
                    problems.add("W failed to restart north after coasting to rest");
            }
            if (step == 150) {
                look(rider, SOUTH);
                if (TWO) look(passenger, NORTH);
            }
            if (step == 153) {
                // This time both the last motion and the last W pointed north.
                if (!(Math.cos(head) < -.99 && z1[123] - p1.z > .3))
                    problems.add("missing south look or coast before second restart");
                key(rider, holder, "Forward", true);
            }
            if (step == SEAT_END) {
                key(rider, holder, "Forward", false);
                if (!(p1.z - z1[153] > .3 && p2.z - z2[153] > .3))
                    problems.add("W failed to restart south after turning at rest");
                carts.get(c1).check(true, true);
                carts.get(c2).check(true, true);
                System.out.printf(Locale.ROOT, "SMOKE restart dz north=%.3f south=%.3f%n",
                        z1[123] - z1[118], p1.z - z1[153]);
            }
            if (step % 3 == 0 || step == 5 || step == 22 || step == 52 || step == SEAT_END)
                System.out.printf(Locale.ROOT,
                        "SMOKE step=%d sim=%.3f z1=%.4f y1=%.4f z2=%.4f y2=%.4f gap=%.5f head=%.3f "
                        + "yaw=%.3f%n",
                        step, times[step], p1.z, p1.y, p2.z, p2.y, gap, head, yaw);
        };
    }
}
