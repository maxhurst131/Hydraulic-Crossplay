package qa;

import net.blay09.mods.waystones.item.BoundScrollItem;
import org.geysermc.hydraulic.protocol.ItemComponentBridge;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;

import static qa.Fixture.*;

final class ItemChecks {
    static void allItems() {
        var totals = new java.util.TreeMap<String, Integer>();
        for (var item : BuiltInRegistries.ITEM) {
            String mod = BuiltInRegistries.ITEM.getKey(item).getNamespace();
            if (!java.util.Set.of("advancednetherite", "waystones", "avaritia", "ae2", "guideme").contains(mod)) continue;
            try {
                slot(item.getDefaultInstance());
                totals.merge(mod, 1, Integer::sum);
            } catch (Throwable failure) {
                throw new AssertionError("Inventory item " + BuiltInRegistries.ITEM.getKey(item), failure);
            }
        }
        log("All inventory slots · " + totals);
    }

    static void registry() {
        var registry = BuiltInRegistries.DATA_COMPONENT_TYPE;
        int start = DataComponentTypes.size();
        log("Component lengths · registry " + registry.size() + " · protocol " + start);
        int unknown = 0;
        for (var type : registry) {
            int id = registry.getId(type);
            String name = registry.getKey(type).toString();
            if (id >= start || !DataComponentTypes.from(id).getKey().asString().equals(name)) {
                if (unknown < 8) log("Component #" + id + " · " + name
                    + " · protocol " + (id < start ? DataComponentTypes.from(id).getKey() : "missing"));
                unknown++;
            }
        }
        check(unknown == 0 && registry.size() == start, "all wire component IDs match the server");
        ItemComponentBridge.start(level.registryAccess());
        check(DataComponentTypes.size() == start, "reinitialization never double registers");
        var bound = item("waystones:bound_scroll");
        ((BoundScrollItem) bound.getItem()).setWaystoneAttunedTo(bound, far.getWaystone());
        slot(bound);
        log("Waystones · bound scroll UUID, name and inventory hash round trip");
        slot(item("waystones:warp_stone"));
        slot(item("avaritia:infinity_ingot"));
    }

    static org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack slot(ItemStack stack) {
        return SlotWire.verify(stack);
    }
}
