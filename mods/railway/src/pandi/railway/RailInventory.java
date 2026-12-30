package pandi.railway;

import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.ecs.InventoryChangeEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.inventory.transaction.SlotTransaction;
import com.hypixel.hytale.server.core.inventory.transaction.Transaction;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.bson.BsonString;

import java.util.Set;

/** Upgrade loose track pieces in place, even when the player's inventory is full. */
final class RailInventory extends EntityEventSystem<EntityStore, InventoryChangeEvent> {
    static final Set<String> LEGACY = Set.of("Pandi_Rail_Slope", "Pandi_Rail_Switch", "Pandi_Rail_Buffer");

    RailInventory() { super(InventoryChangeEvent.class); }

    @Override public Query<EntityStore> getQuery() { return Player.getComponentType(); }

    static void onReady(PlayerReadyEvent event) {
        var player = event.getPlayerRef();
        if (!player.isValid() || Item.getAssetMap().getAsset("Rail") == null) return;
        for (var type : InventoryComponent.HOTBAR_STORAGE_BACKPACK) {
            var section = player.getStore().getComponent(player, type);
            if (section != null) migrate(section.getInventory(), null);
        }
    }

    @Override public void handle(int index, ArchetypeChunk<EntityStore> chunk, Store<EntityStore> store,
                                 CommandBuffer<EntityStore> commands, InventoryChangeEvent event) {
        var type = event.getComponentType();
        if (type != InventoryComponent.Hotbar.getComponentType() && type != InventoryComponent.Storage.getComponentType()
                && type != InventoryComponent.Backpack.getComponentType()) return;
        var change = event.getTransaction();
        if (!change.succeeded() || change instanceof SlotTransaction slot && !legacy(slot.getSlotAfter())) return;
        var player = chunk.getReferenceTo(index);
        var inventory = event.getItemContainer();
        // Finish processing the transfer before writing. A backpack may have been swapped meanwhile.
        commands.run(current -> {
            if (!player.isValid()) return;
            var section = current.getComponent(player, type);
            if (section != null && section.getInventory() == inventory && Item.getAssetMap().getAsset("Rail") != null)
                migrate(inventory, change);
        });
    }

    private static boolean legacy(ItemStack stack) {
        return !ItemStack.isEmpty(stack) && LEGACY.contains(stack.getItemId());
    }

    static void migrate(ItemContainer inventory, Transaction change) {
        for (short slot = 0; slot < inventory.getCapacity(); slot++) {
            if (change != null && !change.wasSlotModified(slot)) continue;
            var stack = inventory.getItemStack(slot);
            if (!legacy(stack)) continue;
            // Change only the saved ID, retaining quantity, metadata and any quality override.
            var info = new ExtraInfo();
            var data = ItemStack.CODEC.encode(stack, info);
            data.put("Id", new BsonString("Rail"));
            // Both paths run on the world thread. Set the slot without resolving the old asset.
            inventory.setItemStackForSlot(slot, ItemStack.CODEC.decode(data, info));
        }
    }
}
