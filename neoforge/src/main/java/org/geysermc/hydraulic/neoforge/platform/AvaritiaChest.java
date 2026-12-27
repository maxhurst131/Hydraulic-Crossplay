package org.geysermc.hydraulic.neoforge.platform;

import committee.nova.mods.avaritia.common.menu.InfinityChestMenu;
import committee.nova.mods.avaritia.common.net.chest.ChannelAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.geysermc.hydraulic.menu.ItemStorageMenu;

import java.util.ArrayList;
import java.util.List;

/** NeoForge 1.4.5 virtual slots are a projection. Transfer by the real component-aware ItemResource key. */
record AvaritiaChest(ServerPlayer player, InfinityChestMenu menu) implements ItemStorageMenu {
    static ItemStorageMenu open(ServerPlayer player, AbstractContainerMenu menu) {
        return menu instanceof InfinityChestMenu chest && chest.slots.size() == 141 ? new AvaritiaChest(player, chest) : null;
    }

    @Override
    public String title() { return "Infinity chest"; }

    @Override
    public boolean available() {
        var tile = menu.getTile();
        return tile != null && !tile.isRemoved() && tile.getLevel() == player.level()
                && menu.getChannelId().equals(tile.getChannelID()) && menu.getOwner().equals(tile.getOwner())
                && !menu.getChest().isRemoved() && menu.canPlayerModify(player);
    }

    @Override
    public Boolean locked() {
        return player.getUUID().equals(menu.getOwner()) && menu.isLocked() == menu.getTile().isLocked() ? menu.isLocked() : null;
    }

    @Override
    public void toggleLock() {
        if (available() && locked() != null) menu.clickMenuButton(player, 0);
    }

    @Override
    public List<Entry> entries() {
        var values = new ArrayList<Entry>();
        for (var stored : menu.getChest().entries()) {
            var key = stored.resource();
            values.add(new Entry() {
                public ItemStack sample() { return key.toStack(1); }
                public long count() { return stored.amount(); }

                public boolean withdraw(boolean single) {
                    if (!available() || menu.getChest().amount(key) != count()) return false;
                    menu.action(single ? ChannelAction.RIGHT_SHIFT : ChannelAction.LEFT_SHIFT, key);
                    return menu.getChest().amount(key) < count();
                }
            });
        }
        return values;
    }
}
