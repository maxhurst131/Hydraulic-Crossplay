package org.geysermc.hydraulic.menu;

import net.minecraft.world.item.ItemStack;
import java.util.List;

public interface BucketStorage {
    record Entry(String name, String detail, boolean selected, int select, int extract, int delete) {}
    ItemStack stack();
    int insert();
    List<Entry> entries();
}
