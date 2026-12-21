package org.geysermc.hydraulic.fabric.platform;

import committee.nova.mods.avaritia.common.menu.InfinityChestMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.geysermc.hydraulic.menu.ItemStorageMenu;

import java.util.ArrayList;
import java.util.List;

/** Fabric 1.4.5 has 36 real player slots, and separate server-managed string keys for storage. */
record AvaritiaChest(ServerPlayer player, InfinityChestMenu menu) implements ItemStorageMenu {
    static ItemStorageMenu open(ServerPlayer player, AbstractContainerMenu menu) {
        return menu instanceof InfinityChestMenu chest && chest.slots.size() == 36 ? new AvaritiaChest(player, chest) : null;
    }

    @Override
    public String title() { return "Infinity chest"; }

    @Override
    public boolean available() {
        var tile = menu.chestTile;
        return menu.player == player && tile != null && !tile.isRemoved() && player.level() == tile.getLevel()
                && player.level().getBlockEntity(menu.blockPos) == tile && !menu.chest.isRemoved()
                && menu.channelID.equals(tile.getChannelID()) && menu.owner.equals(tile.getOwner())
                && (!tile.isLocked() || player.getUUID().equals(tile.getOwner()));
    }

    @Override
    public Boolean locked() {
        return player.getUUID().equals(menu.owner) && menu.locked == menu.chestTile.isLocked() ? menu.locked : null;
    }

    @Override
    public void toggleLock() {
        if (available() && locked() != null) menu.clickMenuButton(player, 0);
    }

    @Override
    public List<Entry> entries() {
        var values = new ArrayList<Entry>();
        menu.chest.storageItems.forEach((key, count) -> {
            var stack = menu.chest.getItemTemplate(key, 1);
            values.add(new Entry() {
                public ItemStack sample() { return stack; }
                public long count() { return count; }

                public boolean withdraw(boolean single) {
                    if (!available() || menu.chest.getRealItemAmount(key) != count
                            || !ItemStack.matches(stack, menu.chest.getItemTemplate(key, 1))) return false;
                    if (single) menu.onRightShiftDummySlot(key);
                    else menu.onLeftShiftDummySlot(key);
                    return menu.chest.getRealItemAmount(key) < count;
                }
            });
        });
        return values;
    }
}
