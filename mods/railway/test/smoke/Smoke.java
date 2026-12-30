package smoke;

import com.hypixel.hytale.builtin.mounts.*;
import com.hypixel.hytale.builtin.mounts.vehicle.MinecartComponent;
import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.RefChangeSystem;
import com.hypixel.hytale.event.IEventDispatcher;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.MovementControllerType;
import com.hypixel.hytale.protocol.PlayerSkin;
import com.hypixel.hytale.protocol.ToClientPacket;
import com.hypixel.hytale.protocol.packets.entities.PlayAnimation;
import com.hypixel.hytale.server.core.*;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.*;
import com.hypixel.hytale.server.core.asset.type.inputaction.InputActionDefinition;
import com.hypixel.hytale.server.core.asset.type.itemanimation.config.ItemPlayerAnimations;
import com.hypixel.hytale.server.core.asset.type.model.config.*;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.hypixel.hytale.server.core.cosmetics.CosmeticsModule;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.player.PlayerInputActionEvent;
import com.hypixel.hytale.server.core.modules.entity.component.*;
import com.hypixel.hytale.server.core.modules.entity.player.*;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.modules.interaction.Interactions;
import com.hypixel.hytale.server.core.plugin.*;
import com.hypixel.hytale.server.core.universe.*;
import com.hypixel.hytale.server.core.universe.world.*;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.*;
import java.util.*;
import java.util.function.IntConsumer;
import org.joml.Vector3d;
import org.joml.Vector3f;
/**
 * Railway integration checks for a disposable 0.8.3 world.
 * Run trainsmoke with CASE=seat (default) or CASE=coupling. TWO=1 adds a second rider.
 * Tests real cart entities, movement queues, mount components and server input events.
 * Client rendering, key bindings and the physical act of clicking Use are not simulated.
 * Each scenario builds rails in the test world and shuts down its server when complete.
 */
public class Smoke extends JavaPlugin {
    private static final float NORTH = 0, SOUTH = (float) Math.PI;
    private static final int SEAT_END = 161;
    private static final String ANIMATIONS = "PandiRailway";
    private static final String KNEEL = "PandiRailKneel";
    private static final boolean TWO = "1".equals(System.getenv("TWO"));
    private final Clock clock = new Clock();
    private final Set<String> problems = new LinkedHashSet<>();
    private final Map<Ref<EntityStore>, RiderCheck> riders = new LinkedHashMap<>();
    private final Map<Ref<EntityStore>, CartCheck> carts = new LinkedHashMap<>();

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
                world.execute(()
                                      -> world.getChunkStore()
                                              .getChunkSectionReferenceAtBlockAsync(10, 250, 10)
                                              .thenAcceptAsync(section -> run(world, section), world)
                                              .exceptionally(error -> {
                                                  finish(error);
                                                  return null;
                                              }));
            }
        });
    }

    private void run(World world, Ref<ChunkStore> ref) {
        var asset = ItemPlayerAnimations.getAssetMap().getAsset(ANIMATIONS);
        var pose = asset == null ? null : asset.getAnimations().get(KNEEL);
        if (pose == null || asset.getAnimations().size() != 1 || !pose.looping
                || !"Characters/Animations/PandiRailway/Kneel.blockyanim".equals(pose.thirdPerson)
                || !pose.thirdPerson.equals(pose.thirdPersonMoving))
            throw new AssertionError("missing looping third-person animation " + ANIMATIONS + "/" + KNEEL);
        var store = world.getEntityStore().getStore();
        var chunks = world.getChunkStore().getStore();
        chunks.tryRemoveComponent(ref, ChunkStore.REGISTRY.getNonTickingComponentType());
        var section = chunks.getComponent(ref,
                com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection.getComponentType());
        section.addKeepLoaded();
        section.resetActiveTimer();
        var blocks = chunks.getComponent(ref, BlockSection.getComponentType());
        var scenario = System.getenv().getOrDefault("CASE", "seat");
        System.out.println("SMOKE scenario=" + scenario + " two=" + TWO);
        var sample = switch (scenario) {
            case "seat" -> seat(store, blocks);
            case "coupling" -> coupling(store, blocks);
            default -> throw new IllegalArgumentException("Expected CASE=seat or CASE=coupling");
        };
        int end = "seat".equals(scenario) ? SEAT_END : 109;
        clock.sample = step -> {
            try {
                carts.forEach((car, check) -> check.observe(store, car));
                riders.forEach((rider, check) -> check.verifyAppearance(store, rider));
                if (step == 0)
                    return;
                section.resetActiveTimer();
                // Leave both simulated players alive long enough to observe dismount cleanup.
                if (step > end) {
                    if (step == end + 3) {
                        riders.forEach((rider, check) -> check.verifyPacket(store, rider, false));
                        finish(null);
                    }
                    return;
                }
                sample.accept(step);
                verifySeats(store);
                if (step == end) {
                    for (var rider : riders.keySet())
                        store.removeComponent(rider, MountedComponent.getComponentType());
                }
            } catch (Throwable error) {
                finish(error);
            }
        };
        clock.target = store;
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
                              List<PlayAnimation> updates) {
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

        void verifyPacket(Store<EntityStore> store, Ref<EntityStore> rider, boolean mounted) {
            int entity = store.getComponent(rider, NetworkId.getComponentType()).getId();
            // The same viewer may also receive the other passenger's pose.
            var packet = updates.reversed().stream().filter(p -> p.entityId == entity).findFirst().orElse(null);
            if (packet == null || packet.slot != AnimationSlot.Action
                    || !Objects.equals(packet.animationId, mounted ? KNEEL : null)
                    || !Objects.equals(packet.itemAnimationsId, mounted ? ANIMATIONS : null))
                throw new AssertionError("incorrect local rider Action packet, mounted=" + mounted);
            if (!mounted) {
                if (store.getComponent(rider, MountedComponent.getComponentType()) != null)
                    throw new AssertionError("rider did not dismount");
                System.out.println("SMOKE dismounted with unchanged model and skin, Action stopped");
            }
        }
    }

    private void verifySeats(Store<EntityStore> store) {
        for (var rider : riders.keySet()) {
            var seat = store.getComponent(rider, MountedComponent.getComponentType());
            if (seat == null || seat.getMovementControllerType() != MovementControllerType.Passenger
                    || !"Cart".equals(seat.getAnchorNodeName()))
                problems.add("missing Cart anchor or Passenger controller");
            var check = riders.get(rider);
            // Allow three input steps for the local pose packet.
            if (clock.step >= check.mountedStep() + 3)
                check.verifyPacket(store, rider, true);
            if (clock.step == check.mountedStep() + 3)
                System.out.println("SMOKE mounted model=" + check.original().assetId
                        + " Action=" + ANIMATIONS + "/" + KNEEL);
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
        var h = EntityStore.REGISTRY.newHolder();
        var m = Model.createRandomScaleModel(ModelAsset.getAssetMap().getAsset("Minecart"));
        h.addComponent(TransformComponent.getComponentType(),
                new TransformComponent(new Vector3d(10.5, 250.1, z + .5), new Rotation3f(0, yaw, 0)));
        h.ensureComponent(UUIDComponent.getComponentType());
        h.addComponent(PersistentModel.getComponentType(), new PersistentModel(m.toReference()));
        h.addComponent(ModelComponent.getComponentType(), new ModelComponent(m));
        h.addComponent(BoundingBox.getComponentType(), new BoundingBox(m.getBoundingBox()));
        // Deliberately omit Use so the plugin must restore the interaction for old carts.
        h.ensureComponent(Interactable.getComponentType());
        h.putComponent(MinecartComponent.getComponentType(), new MinecartComponent("Rail_Kart"));
        var cart = s.addEntity(h, AddReason.SPAWN);
        ensureNetworkId(s, cart);
        carts.put(cart, new CartCheck(z, yaw));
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
            this.previous = new Vector3d(10.5, 250.1, z + .5);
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

    /** Start north, release W at speed, couple to a parked third car, then reverse all three. */
    IntConsumer coupling(Store<EntityStore> store, BlockSection block) {
        int rail = BlockType.getAssetMap().getIndex("Rail");
        for (int z = 3; z <= 28; z++) block.set(10, 250, z, rail, 0, 0);
        var c1 = spawn(store, 21, NORTH);
        var c2 = spawn(store, 22, NORTH);
        var c3 = spawn(store, 7, SOUTH);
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
            var p1 = store.getComponent(c1, TransformComponent.getComponentType()).getPosition();
            var p2 = store.getComponent(c2, TransformComponent.getComponentType()).getPosition();
            var p3 = store.getComponent(c3, TransformComponent.getComponentType()).getPosition();
            for (var c : List.of(c1, c2, c3)) {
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
                new TransformComponent(new Vector3d(10.5, 250.1, z + .5), new Rotation3f(0, yaw, 0)));
        h.addComponent(HeadRotation.getComponentType(), new HeadRotation(new Rotation3f(0, yaw, 0)));
        // Capture outgoing Action packets without a live client.
        var updates = new ArrayList<PlayAnimation>();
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
                        return true;
                    }
                }, new ChunkTracker());
        h.ensureComponent(PlayerInput.getComponentType());
        var rider = store.addEntity(h, AddReason.SPAWN);
        ensureNetworkId(store, rider);
        player.addedToStore(rider);
        var check = new RiderCheck(clock.step, modelComponent, skin,
                model.toPacket().clone(), skin.getPlayerSkin().clone(), updates);
        riders.put(rider, check);
        store.addComponent(rider, PlayerRef.getComponentType(), player);
        store.addComponent(rider, MountedComponent.getComponentType(),
                MountedComponent.forEntity(
                        cart, 0, "Mount-Attachment", new Vector3f(), MovementControllerType.Minecart));
        check.verifyAppearance(store, rider);
        return rider;
    }

    void look(Ref<EntityStore> rider, float yaw) {
        // Use the same input queue that GamePacketHandler fills for the Passenger controller.
        var head = new com.hypixel.hytale.protocol.Direction();
        head.yaw = yaw;
        rider.getStore()
                .getComponent(rider, PlayerInput.getComponentType())
                .queue(new PlayerInput.SetHead(head));
    }
    /** Opposite-facing carts. W uses the current view at rest and keeps its direction while rolling. */
    IntConsumer seat(Store<EntityStore> store, BlockSection block) {
        // Keep the five ascending rails and both plateaus within y=224..255.
        int rail = BlockType.getAssetMap().getIndex("Rail");
        int ramp = BlockType.getAssetMap().getIndex("Pandi_Rail_Slope");
        int south = RotationTuple.index(Rotation.OneEighty, Rotation.None, Rotation.None);
        for (int z = 1; z < 10; z++) block.set(10, 250, z, rail, 0, 0);
        for (int z = 10; z < 15; z++) block.set(10, 250 + z - 10, z, ramp, south, 0);
        for (int z = 15; z < 30; z++) block.set(10, 255, z, rail, 0, 0);
        var c1 = spawn(store, 5, NORTH);
        var c2 = spawn(store, 4, SOUTH);
        var rider = mount(store, c1, 5, NORTH);

        var holder = new Player();
        var times = new double[SEAT_END + 1];
        var z1 = new double[SEAT_END + 1];
        var z2 = new double[SEAT_END + 1];
        var gaps = new ArrayList<Double>();
        return step -> {
            if (step == 4 && TWO)
                mount(store, c2, 4, NORTH);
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
                look(rider, SOUTH);
            }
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
                if (Math.cos(head) < .99)
                    problems.add("north look not received while moving");
                if (z1[step] + 1e-5 < z1[step - 1])
                    problems.add("turned around after head movement");
            }
            double gap = p1.distance(p2);
            if (p1.z > 10.05 && p1.z < 14.95 && p2.z > 10.05 && p2.z < 14.95) {
                gaps.add(gap);
                if (Math.abs(gap - 1) > .005)
                    problems.add("incline spacing");
                if (Math.abs(p1.y - 250.1 - (p1.z - 10)) > .005
                        || Math.abs(p2.y - 250.1 - (p2.z - 10)) > .005)
                    problems.add("cart left incline");
            }
            if (step == 52) {
                if (p1.z < 16 || Math.abs(p1.y - 255.1) > .01 || Math.abs(p2.y - 255.1) > .01)
                    problems.add("did not climb 5 blocks");
                if (gaps.size() < 4)
                    problems.add("too few grade samples");
                key(rider, holder, "Forward", false);
                key(rider, holder, "Back", true);
            }
            if (step == 70) {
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
            if (step == 150)
                look(rider, SOUTH);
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
