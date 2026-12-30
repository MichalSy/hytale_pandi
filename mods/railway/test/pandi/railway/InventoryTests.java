package pandi.railway;

import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.EmptyItemContainer;
import com.hypixel.hytale.server.core.inventory.container.SimpleItemContainer;
import com.hypixel.hytale.server.core.inventory.transaction.Transaction;
import org.bson.BsonDocument;
import org.bson.BsonInt32;
import org.bson.BsonString;

import java.util.ArrayList;

final class InventoryTests {
    // Load the saved stack as Hytale does, without a running server or the old item definitions.
    private static ItemStack stack(String id, int quantity) {
        var saved = new BsonDocument("Id", new BsonString(id)).append("Quantity", new BsonInt32(quantity));
        if (quantity > 1) {
            saved.put("QualityOverride", new BsonInt32(2));
            saved.put("Metadata", new BsonDocument("Label", new BsonString("Station")));
        }
        return ItemStack.CODEC.decode(saved, new ExtraInfo());
    }

    static void run() {
        RailInventory.migrate(EmptyItemContainer.INSTANCE, null);
        var ids = new String[]{"Pandi_Rail_Slope", "Pandi_Rail_Switch", "Pandi_Rail_Buffer",
                "Rail", "Rail_Kart", "Pandi_Rail_Buffer_Other"};
        var full = new SimpleItemContainer((short)ids.length);
        for (short i = 0; i < ids.length; i++) full.setItemStackForSlot(i, stack(ids[i], i+1));
        var changes = new ArrayList<Transaction>();
        full.registerChangeEvent(e -> changes.add(e.transaction()));
        RailInventory.migrate(full, null);
        RailInventory.migrate(full, null);
        assert changes.size() == 3 : "Repeat visits must not rewrite converted or unrelated stacks";
        for (short i = 0; i < ids.length; i++) {
            var expected = stack(i < 3 ? "Rail" : ids[i], i+1);
            assert ItemStack.CODEC.encode(full.getItemStack(i), new ExtraInfo())
                    .equals(ItemStack.CODEC.encode(expected, new ExtraInfo())) : "Changed stack data in slot " + i;
        }

        var chest = new SimpleItemContainer((short)4);
        var bag = new SimpleItemContainer((short)18);
        var untouched = stack("Pandi_Rail_Slope", 7);
        bag.setItemStackForSlot((short)0, untouched);
        chest.setItemStackForSlot((short)1, stack("Pandi_Rail_Buffer", 8));
        changes.clear();
        bag.registerChangeEvent(e -> changes.add(e.transaction()));
        short target = 16;
        var move = chest.moveItemStackFromSlotToSlot((short)1, 3, bag, target);
        assert move.succeeded() && changes.size() == 1;
        RailInventory.migrate(bag, changes.getFirst());
        assert bag.getItemStack(target).getItemId().equals("Rail") && bag.getItemStack(target).getQuantity() == 3;
        assert bag.getItemStack((short)0) == untouched;
        assert chest.getItemStack((short)1).getItemId().equals("Pandi_Rail_Buffer");
        assert chest.getItemStack((short)1).getQuantity() == 5;

        // A later operation can reuse the same slot before the deferred task runs.
        var queued = bag.setItemStackForSlot(target, stack("Pandi_Rail_Switch", 4));
        var replacement = stack("Rail_Kart", 1);
        bag.setItemStackForSlot(target, replacement);
        RailInventory.migrate(bag, queued);
        assert bag.getItemStack(target) == replacement;
    }
}
