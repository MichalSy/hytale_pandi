package smoke;

import com.hypixel.hytale.builtin.mounts.*;
import com.hypixel.hytale.builtin.mounts.vehicle.MinecartComponent;
import com.hypixel.hytale.component.*;
import com.hypixel.hytale.event.IEventDispatcher;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.MovementControllerType;
import com.hypixel.hytale.server.core.*;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.*;
import com.hypixel.hytale.server.core.asset.type.inputaction.InputActionDefinition;
import com.hypixel.hytale.server.core.asset.type.model.config.*;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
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
    private static final boolean TWO = "1".equals(System.getenv("TWO"));
    private final Clock clock = new Clock();
    private final Set<String> problems = new LinkedHashSet<>();
    private final List<Ref<EntityStore>> riders = new ArrayList<>();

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
            if (elapsed + 1e-6 < .1 * (step + 1))
                return;
            int current = ++step;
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
        int end = "seat".equals(scenario) ? 70 : 109;
        clock.sample = step -> {
            try {
                section.resetActiveTimer();
                sample.accept(step);
                verifySeats(store);
                if (step == end)
                    finish(null);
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
            for (var rider : riders) {
                if (rider.isValid())
                    rider.getStore().tryRemoveComponent(rider, PlayerRef.getComponentType());
            }
            System.out.println("SMOKE " + (problems.isEmpty() ? "PASS" : problems));
        } finally {
            HytaleServer.get().shutdownServer();
        }
    }

    private void verifySeats(Store<EntityStore> store) {
        for (var rider : riders) {
            var seat = store.getComponent(rider, MountedComponent.getComponentType());
            if (seat == null || seat.getMovementControllerType() != MovementControllerType.Passenger
                    || !"Cart".equals(seat.getAnchorNodeName()))
                problems.add("missing Cart anchor or Passenger controller");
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

    Ref<EntityStore> spawn(Store<EntityStore> s, int z) {
        var h = EntityStore.REGISTRY.newHolder();
        var m = Model.createRandomScaleModel(ModelAsset.getAssetMap().getAsset("Minecart"));
        h.addComponent(TransformComponent.getComponentType(),
                new TransformComponent(new Vector3d(10.5, 250.1, z + .5), new Rotation3f()));
        h.ensureComponent(UUIDComponent.getComponentType());
        h.addComponent(PersistentModel.getComponentType(), new PersistentModel(m.toReference()));
        h.addComponent(ModelComponent.getComponentType(), new ModelComponent(m));
        h.addComponent(BoundingBox.getComponentType(), new BoundingBox(m.getBoundingBox()));
        // Deliberately omit Use so the plugin must restore the interaction for old carts.
        h.ensureComponent(Interactable.getComponentType());
        h.putComponent(MinecartComponent.getComponentType(), new MinecartComponent("Rail_Kart"));
        var cart = s.addEntity(h, AddReason.SPAWN);
        // Wheels are only sent to tracked entities. Match a normal networked cart even in a world without
        // clients.
        if (s.getComponent(cart, NetworkId.getComponentType()) == null)
            s.addComponent(cart, NetworkId.getComponentType(),
                    new NetworkId(s.getExternalData().takeNextNetworkId()));
        return cart;
    }
    /** Observe the server-side Status slot. Sampling can skip or repeat indices at speed. */
    private final class WheelCheck {
        private final Set<String> moving = new LinkedHashSet<>();
        private final Set<String> stopped = new LinkedHashSet<>();
        private final Set<String> backing = new LinkedHashSet<>();
        void observe(Store<EntityStore> store, Ref<EntityStore> car, int step) {
            // Sample only stable intervals to allow the model update and the first pose to land.
            Set<String> samples = step >= 39 && step <= 68 ? moving
                    : step >= 78 && step <= 86             ? stopped
                    : step >= 90 && step <= 105            ? backing
                                                           : null;
            if (samples == null)
                return;
            var active = store.getComponent(car, ActiveAnimationComponent.getComponentType());
            String value =
                    active == null ? null : active.getActiveAnimations()[AnimationSlot.Status.ordinal()];
            if (value == null || !value.matches("PandiWheel([0-9]|1[0-9]|2[0-3])")) {
                problems.add("missing wheel status " + value);
                return;
            }
            var model = store.getComponent(car, ModelComponent.getComponentType()).getModel();
            if (!model.getAnimationSetMap().containsKey(value))
                problems.add("unregistered wheel status " + value);
            samples.add(value);
        }
        void check() {
            System.out.println("SMOKE wheel states moving=" + moving.size() + " stopped=" + stopped
                    + " reverse=" + backing.size());
            if (moving.size() < 2 || backing.size() < 2 || stopped.size() != 1)
                problems.add("wheel state transitions");
        }
    }

    /** Start north, release W at speed, couple to a parked third car, then reverse all three. */
    IntConsumer coupling(Store<EntityStore> store, BlockSection block) {
        int rail = BlockType.getAssetMap().getIndex("Rail");
        for (int z = 3; z <= 28; z++) block.set(10, 250, z, rail, 0, 0);
        var c1 = spawn(store, 21);
        var c2 = spawn(store, 22);
        var c3 = spawn(store, 7);
        var prev = new double[] {21.5, 22.5, 7.5};
        var times = new double[110];
        var pos = new double[110];
        var rider = mount(store, c1, 21);
        var inputHolder = new Player();
        var wheels = new WheelCheck();
        return step -> {
            if (step == 4 && TWO)
                mount(store, c2, 22);
            wheels.observe(store, c1, step);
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
                wheels.check();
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
    Ref<EntityStore> mount(Store<EntityStore> store, Ref<EntityStore> cart, int z) {
        var h = EntityStore.REGISTRY.newHolder();
        h.ensureComponent(UUIDComponent.getComponentType());
        h.addComponent(TransformComponent.getComponentType(),
                new TransformComponent(new Vector3d(10.5, 250.1, z + .5), new Rotation3f()));
        h.addComponent(HeadRotation.getComponentType(), new HeadRotation());
        // A simulated rider has no live network connection. Outgoing packets are intentionally discarded.
        var player = new PlayerRef(h, UUID.randomUUID(), "SimRail" + z,
                "en-US", new com.hypixel.hytale.server.core.io.PacketHandler(null, null) {
                    public String getIdentifier() {
                        return "smoke";
                    }
                    public void accept(com.hypixel.hytale.protocol.ToServerPacket p) {}
                    public void writeNoCache(com.hypixel.hytale.protocol.ToClientPacket p) {}
                    public void write(com.hypixel.hytale.protocol.ToClientPacket p) {}
                    public boolean writePacket(com.hypixel.hytale.protocol.ToClientPacket p, boolean cache) {
                        return true;
                    }
                }, new ChunkTracker());
        h.ensureComponent(PlayerInput.getComponentType());
        var rider = store.addEntity(h, AddReason.SPAWN);
        player.addedToStore(rider);
        riders.add(rider);
        store.addComponent(rider, PlayerRef.getComponentType(), player);
        store.addComponent(rider, MountedComponent.getComponentType(),
                MountedComponent.forEntity(
                        cart, 0, "Mount-Attachment", new Vector3f(), MovementControllerType.Minecart));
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
    /** Two north-facing carts. Turn south before W, turn back while holding W, then brake with S. */
    IntConsumer seat(Store<EntityStore> store, BlockSection block) {
        // Keep the five ascending rails and both plateaus within y=224..255.
        int rail = BlockType.getAssetMap().getIndex("Rail");
        int ramp = BlockType.getAssetMap().getIndex("Pandi_Rail_Slope");
        int south = RotationTuple.index(Rotation.OneEighty, Rotation.None, Rotation.None);
        for (int z = 1; z < 10; z++) block.set(10, 250, z, rail, 0, 0);
        for (int z = 10; z < 15; z++) block.set(10, 250 + z - 10, z, ramp, south, 0);
        for (int z = 15; z < 30; z++) block.set(10, 255, z, rail, 0, 0);
        var c1 = spawn(store, 5);
        var c2 = spawn(store, 4);
        var rider = mount(store, c1, 5);

        var holder = new Player();
        final int end = 70;
        var times = new double[end + 1];
        var z1 = new double[end + 1];
        var gaps = new ArrayList<Double>();
        return step -> {
            if (step == 4 && TWO)
                mount(store, c2, 4);
            var cart = store.getComponent(c1, TransformComponent.getComponentType());
            var p1 = cart.getPosition();
            var p2 = store.getComponent(c2, TransformComponent.getComponentType()).getPosition();
            var head = store.getComponent(rider, HeadRotation.getComponentType()).getRotation().yaw();
            var yaw = cart.getRotation().yaw();
            times[step] = clock.elapsed;
            z1[step] = p1.z;
            if (step == 5) {
                if (Math.cos(yaw) < .99 || Math.cos(head) < .99)
                    problems.add("initial pose not north");
                look(rider, (float) Math.PI);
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
                look(rider, 0f);
            }
            if (step >= 25 && step <= 52) {
                if (Math.cos(head) < .99)
                    problems.add("north look not received while moving");
                if (z1[step] + 1e-5 < z1[step - 1])
                    problems.add("turned around after head movement");
                if (Math.cos(yaw) > -.99)
                    problems.add("cart yaw left south heading while moving");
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
            if (step == end) {
                key(rider, holder, "Back", false);
                double before = -forwardSpeed(times, z1, 48, 52), early = -forwardSpeed(times, z1, 52, 55),
                       late = -forwardSpeed(times, z1, 55, 58), reverse = -forwardSpeed(times, z1, 65, 70);
                System.out.printf(Locale.ROOT,
                        "SMOKE beforeS=%.3f earlyS=%.3f lateS=%.3f reverse=%.3f slopeGap=%s%n", before, early,
                        late, reverse, gaps.stream().mapToDouble(Double::doubleValue).summaryStatistics());
                if (!(before > early && early > late && late > 0 && reverse < 0))
                    problems.add("S failed to brake then reverse");
            }
            if (step % 3 == 0 || step == 5 || step == 22 || step == 52 || step == end)
                System.out.printf(Locale.ROOT,
                        "SMOKE step=%d sim=%.3f z1=%.4f y1=%.4f z2=%.4f y2=%.4f gap=%.5f head=%.3f "
                        + "yaw=%.3f%n",
                        step, times[step], p1.z, p1.y, p2.z, p2.y, gap, head, yaw);
        };
    }
}
