package org.geysermc.hydraulic.avaritia;

import committee.nova.mods.avaritia.common.item.misc.InfinityBucketItem;
import committee.nova.mods.avaritia.common.menu.InfinityBucketMenu;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.geysermc.hydraulic.menu.BucketStorage;

import java.util.ArrayList;
import java.util.List;

/**
 * Compile separately for each loader. Re-Avaritia's fluid and creature
 * records have different JVM descriptors, even where the names match.
 */
public record BucketContents(InfinityBucketMenu menu) implements BucketStorage {
    public static BucketStorage open(AbstractContainerMenu menu) {
        return menu instanceof InfinityBucketMenu bucket && menu.slots.size() == 37 && bucket.ownerValid()
                ? new BucketContents(bucket) : null;
    }

    @Override public ItemStack stack() { return menu.getBucket(); }

    @Override public int insert() { return InfinityBucketMenu.ACTION_INSERT_CARRIED; }

    @Override
    public List<Entry> entries() {
        var result = new ArrayList<Entry>();
        var item = stack();
        var selection = InfinityBucketItem.getControl(item);
        var fluids = InfinityBucketItem.getFluids(item);
        for (int i = 0; i < Math.min(1000, fluids.size()); i++) {
            var fluid = fluids.get(i);
            String name = InfinityBucketItem.getFluidName(fluid).replace("minecraft:", "").replace('_', ' ');
            result.add(new Entry(name, fluid.getAmount() + " mB", !selection.creatureSelected() && selection.selectedIndex() == i,
                    InfinityBucketMenu.ACTION_SELECT_FLUID + i, InfinityBucketMenu.ACTION_EXTRACT_FLUID + i,
                    InfinityBucketMenu.ACTION_DELETE_FLUID + i));
        }
        var creatures = InfinityBucketItem.getCreatures(item);
        for (int i = 0; i < Math.min(1000, creatures.size()); i++) {
            result.add(new Entry(creatures.get(i).displayName().getString(), "Creature",
                    selection.creatureSelected() && selection.selectedIndex() == i,
                    InfinityBucketMenu.ACTION_SELECT_CREATURE + i, InfinityBucketMenu.ACTION_EXTRACT_CREATURE + i,
                    InfinityBucketMenu.ACTION_DELETE_CREATURE + i));
        }
        return result;
    }
}
