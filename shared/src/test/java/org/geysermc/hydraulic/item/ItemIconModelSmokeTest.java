package org.geysermc.hydraulic.item;

import net.kyori.adventure.key.Key;
import team.unnamed.creative.item.ItemModel;
import team.unnamed.creative.item.ReferenceItemModel;
import team.unnamed.creative.item.property.ItemBooleanProperty;
import team.unnamed.creative.item.property.ItemNumericProperty;
import team.unnamed.creative.item.property.ItemStringProperty;
import team.unnamed.creative.item.tint.TintSource;

import java.util.List;

public final class ItemIconModelSmokeTest {
    private static int passed;

    public static void main(String[] args) {
        ReferenceItemModel idle = ItemModel.reference(Key.key("example:alternate/idle"));
        ReferenceItemModel active = ItemModel.reference(Key.key("example:alternate/active"));
        var empty = ItemModel.empty();

        check(ItemIconModel.resolve(idle, ref -> true) == idle, "nonstandard model path");
        check(ItemIconModel.resolve(idle, ref -> false) == null, "missing model");
        check(ItemIconModel.resolve(empty, ref -> true) == null, "empty model");
        check(ItemIconModel.resolve(null, ref -> true) == null, "missing fallback");

        ItemModel condition = ItemModel.conditional(ItemBooleanProperty.usingItem(), active, idle);
        check(ItemIconModel.resolve(condition, ref -> true) == idle, "idle model wins");
        check(ItemIconModel.resolve(condition, ref -> ref == active) == active, "use active if idle is unavailable");
        check(ItemIconModel.resolve(condition, ref -> false) == null, "both references missing");
        ItemModel select = ItemModel.select(ItemStringProperty.displayContext(), List.of(), condition);
        check(ItemIconModel.resolve(select, ref -> true) == idle, "nested select fallback");
        ItemModel range = ItemModel.rangeDispatch(ItemNumericProperty.useDuration(), 1, List.of(), select);
        check(ItemIconModel.resolve(range, ref -> true) == idle, "nested range fallback");
        check(ItemIconModel.resolve(ItemModel.composite(empty, active, range), ref -> ref == idle) == idle,
                "skip empty and missing composite components");
        check(ItemIconModel.resolve(ItemModel.composite(empty), ref -> true) == null, "empty composite");
        var tint = TintSource.constant(0xf0f0f0);
        var tinted = ItemModel.reference(Key.key("example:alternate/tinted"), tint);
        check(ItemIconModel.resolve(tinted, ref -> true).tints().equals(List.of(tint)), "reference retains tint");
        System.out.println("Item icon model: " + passed + " checks passed");
    }

    private static void check(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label);
        }
        passed++;
    }
}
