package org.geysermc.hydraulic.item;

import team.unnamed.creative.item.CompositeItemModel;
import team.unnamed.creative.item.ConditionItemModel;
import team.unnamed.creative.item.ItemModel;
import team.unnamed.creative.item.RangeDispatchItemModel;
import team.unnamed.creative.item.ReferenceItemModel;
import team.unnamed.creative.item.SelectItemModel;
import team.unnamed.creative.item.SpecialItemModel;
import team.unnamed.creative.item.property.ItemStringProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Select a static inventory view, preserving all drawable parts of a composite. */
final class ItemIconModel {
    private ItemIconModel() {}

    static ReferenceItemModel resolve(ItemModel model, Predicate<ReferenceItemModel> available) {
        var parts = parts(model, available);
        return parts.isEmpty() ? null : parts.getFirst();
    }

    static List<ReferenceItemModel> parts(ItemModel model, Predicate<ReferenceItemModel> available) {
        var result = new ArrayList<ReferenceItemModel>();
        collect(model, available, result, 0);
        return result;
    }

    private static void collect(ItemModel model, Predicate<ReferenceItemModel> available,
                                List<ReferenceItemModel> result, int depth) {
        if (depth > 32 || result.size() >= 32) return;
        int before = result.size();
        if (model instanceof ReferenceItemModel reference) {
            if (available.test(reference)) result.add(reference);
        } else if (model instanceof SpecialItemModel special) {
            collect(ItemModel.reference(special.base()), available, result, depth + 1);
        } else if (model instanceof SelectItemModel select) {
            if (select.property().equals(ItemStringProperty.displayContext())) {
                for (var choice : select.cases()) {
                    if (choice.when().stream().anyMatch(value -> value.isJsonPrimitive() && value.getAsString().equals("gui"))) {
                        collect(choice.model(), available, result, depth + 1);
                        if (result.size() != before) return;
                    }
                }
            }
            collect(select.fallback(), available, result, depth + 1);
        } else if (model instanceof RangeDispatchItemModel range) {
            collect(range.fallback(), available, result, depth + 1);
            if (result.size() == before && !range.entries().isEmpty()) {
                collect(range.entries().getFirst().model(), available, result, depth + 1);
            }
        } else if (model instanceof ConditionItemModel condition) {
            collect(condition.onFalse(), available, result, depth + 1);
            if (result.size() == before) collect(condition.onTrue(), available, result, depth + 1);
        } else if (model instanceof CompositeItemModel composite) {
            for (var part : composite.models()) collect(part, available, result, depth + 1);
        }
    }
}
