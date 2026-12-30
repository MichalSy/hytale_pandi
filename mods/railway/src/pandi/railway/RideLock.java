package pandi.railway;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.packets.inventory.SetActiveSlot;
import com.hypixel.hytale.server.core.event.events.player.RemovedPlayerFromWorldEvent;
import com.hypixel.hytale.server.core.inventory.ActiveSlotInventoryComponent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.modules.entity.component.PreventInventoryAccess;
import com.hypixel.hytale.server.core.modules.interaction.Interactions;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.EnumMap;
import java.util.Map;

/** The cart owns only the selection. Never move or replace a player's stacks. */
final class RideLock implements Component<EntityStore> {
    private static final byte NONE = -1;
    // Override the hand bindings at their source. A blanket OverrideAll would
    // also suppress ClientInputAction events for driving on Hytale 0.8.3.
    private static final String SEATED = "Pandi_Rail_Seated";
    private static final InteractionType[] HANDS = {InteractionType.SwapFrom, InteractionType.SwapTo,
            InteractionType.Primary, InteractionType.Secondary, InteractionType.Pick};
    private final boolean ownsGuard;
    private final Map<InteractionType,String> previous;
    private final byte main, offhand, tool;

    RideLock() { this(false,null,NONE,NONE,NONE); }

    private RideLock(boolean guard, Interactions actions, byte main, byte offhand, byte tool) {
        this.ownsGuard = guard;
        previous = actions == null ? null : new EnumMap<>(InteractionType.class);
        if (actions != null) previous.putAll(actions.getInteractions());
        this.main = main;
        this.offhand = offhand;
        this.tool = tool;
    }

    @Override public RideLock clone() { return this; }

    private static byte selected(ActiveSlotInventoryComponent inventory) {
        return inventory == null ? NONE : inventory.getActiveSlot();
    }

    private static void select(ActiveSlotInventoryComponent section, byte slot, PlayerRef player,
                               Ref<EntityStore> rider, ComponentAccessor<EntityStore> store) {
        if (section == null || section.getActiveSlot() == slot || slot >= section.getInventory().getCapacity()) return;
        section.setActiveSlot(slot,rider,store);
        if (player != null) player.getPacketHandler().writeNoCache(new SetActiveSlot(section.getSectionId(),slot));
    }

    static void update(ComponentType<EntityStore,RideLock> type, Ref<EntityStore> rider, boolean seated,
                       CommandBuffer<EntityStore> commands) {
        var lock = commands.getComponent(rider,type);
        if (seated == (lock != null)) return;
        var player = commands.getComponent(rider,PlayerRef.getComponentType());
        if (seated && player == null) return;
        var guard = PreventInventoryAccess.getComponentType();
        var bar = commands.getComponent(rider,InventoryComponent.Hotbar.getComponentType());
        var utility = commands.getComponent(rider,InventoryComponent.Utility.getComponentType());
        var tools = commands.getComponent(rider,InventoryComponent.Tool.getComponentType());
        var interactions = Interactions.getComponentType();
        var actions = commands.getComponent(rider,interactions);
        if (seated) {
            boolean own = commands.getComponent(rider,guard) == null;
            boolean usingTool = tools != null && tools.isUsingToolsItem();
            commands.addComponent(rider,type,new RideLock(own,actions,
                    selected(bar),selected(utility),usingTool ? selected(tools) : NONE));
            if (own) commands.addComponent(rider,guard,PreventInventoryAccess.INSTANCE);
            var bindings = actions == null ? new Interactions() : actions;
            for (var hand : HANDS) bindings.setInteractionId(hand,SEATED);
            if (actions == null) commands.addComponent(rider,interactions,bindings);
            if (usingTool) select(tools,NONE,player,rider,commands);
            select(utility,NONE,player,rider,commands);
            select(bar,NONE,player,rider,commands);
        } else {
            if (lock.ownsGuard) commands.tryRemoveComponent(rider,guard);
            commands.tryRemoveComponent(rider,type);
            if (lock.restore(actions)) commands.tryRemoveComponent(rider,interactions);
            select(bar,lock.main,player,rider,commands);
            select(utility,lock.offhand,player,rider,commands);
            if (lock.tool != NONE) select(tools,lock.tool,player,rider,commands);
        }
    }

    static void leave(ComponentType<EntityStore,RideLock> type, RemovedPlayerFromWorldEvent event) {
        var holder = event.getHolder();
        var lock = holder.getComponent(type);
        if (lock == null) return;
        if (lock.ownsGuard) holder.tryRemoveComponent(PreventInventoryAccess.getComponentType());
        holder.tryRemoveComponent(type);
        var interactions = Interactions.getComponentType();
        if (lock.restore(holder.getComponent(interactions))) holder.tryRemoveComponent(interactions);
        var store = event.getWorld().getEntityStore().getStore();
        var bar = holder.getComponent(InventoryComponent.Hotbar.getComponentType());
        var utility = holder.getComponent(InventoryComponent.Utility.getComponentType());
        var tools = holder.getComponent(InventoryComponent.Tool.getComponentType());
        if (bar != null) bar.setActiveSlot(lock.main,holder,store);
        if (utility != null) utility.setActiveSlot(lock.offhand,holder,store);
        if (tools != null && lock.tool != NONE) tools.setActiveSlot(lock.tool,holder,store);
    }

    private boolean restore(Interactions actions) {
        if (actions == null) return false;
        for (var hand : HANDS) {
            if (!SEATED.equals(actions.getInteractionId(hand))) continue;
            String original = previous == null ? null : previous.get(hand);
            if (original == null) actions.removeInteractionId(hand);
            else actions.setInteractionId(hand,original);
        }
        return previous == null && actions.isEmpty() && actions.getInteractionHint() == null;
    }
}
