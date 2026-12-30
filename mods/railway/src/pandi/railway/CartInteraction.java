package pandi.railway;

import com.hypixel.hytale.builtin.mounts.vehicle.MinecartComponent;
import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.RefSystem;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.modules.entity.component.Interactable;
import com.hypixel.hytale.server.core.modules.interaction.Interactions;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.RootInteraction;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

/** Older demo carts were spawned without the normal Rail_Kart mount interaction. */
final class CartInteraction extends RefSystem<EntityStore> {
    private static final String USE = "***Rail_Kart_Interactions_Secondary_Interactions_0_CartInteractions_Use";

    @Override public Query<EntityStore> getQuery() {
        return Query.and(MinecartComponent.getComponentType(),Interactable.getComponentType());
    }

    @Override public void onEntityAdded(Ref<EntityStore> ref, AddReason reason, Store<EntityStore> store,
                                        CommandBuffer<EntityStore> commands) {
        var cart = store.getComponent(ref,MinecartComponent.getComponentType());
        if (!"Rail_Kart".equals(cart.getSourceItem())) return;
        var actions = store.getComponent(ref,Interactions.getComponentType());
        if (actions != null && (actions.isOverrideAll() || actions.getInteractionId(InteractionType.Use) != null)) return;
        if (RootInteraction.getAssetMap().getAsset(USE) == null) return;
        if (actions == null) {
            actions = new Interactions();
            actions.setInteractionId(InteractionType.Use,USE);
            commands.addComponent(ref,Interactions.getComponentType(),actions);
        } else {
            actions.setInteractionId(InteractionType.Use,USE);
        }
    }

    @Override public void onEntityRemove(Ref<EntityStore> ref, RemoveReason reason, Store<EntityStore> store,
                                         CommandBuffer<EntityStore> commands) {}
}
