package org.geysermc.hydraulic.neoforge.platform;

import committee.nova.mods.avaritia.common.menu.TesseractChannelMenu;
import committee.nova.mods.avaritia.common.menu.TesseractMenu;
import committee.nova.mods.avaritia.common.tile.TesseractTile;
import committee.nova.mods.avaritia.core.channel.Channel;
import committee.nova.mods.avaritia.core.channel.ServerChannel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.geysermc.hydraulic.avaritia.ChannelPicker;
import org.geysermc.hydraulic.menu.ItemStorageMenu;

import java.util.ArrayList;
import java.util.List;

/** Bind a form to one actual block, channel and owner, even if another player reconnects the block. */
record Tesseract(ServerPlayer player, TesseractMenu menu, TesseractTile tile, ServerChannel channel) implements ItemStorageMenu {
    static ItemStorageMenu open(ServerPlayer player, AbstractContainerMenu menu) {
        if (menu instanceof TesseractChannelMenu selector) return new Picker(player, selector);
        return menu instanceof TesseractMenu main && player.level().getBlockEntity(main.getBlockPos()) instanceof TesseractTile tile
                ? new Tesseract(player, main, tile, tile.getChannel()) : null;
    }

    private static final class Picker extends ChannelPicker {
        Picker(ServerPlayer player, TesseractChannelMenu menu) { super(player, menu); }
        @Override public boolean available() {
            return super.available() && menu.canPlayerModify(player) && manager.isSelecting(player, menu.getTerminalOwner());
        }
        @Override public void createPrivate(String name) {
            if (available()) menu.addChannel(player, name, false);
        }
        @Override public void select(Choice choice) {
            if (available()) menu.setChannel(player, type(choice), choice.number());
        }
        @Override public void rename(Choice choice, String name) {
            if (available() && choice.owned()) menu.renameChannel(player, type(choice), choice.number(), name);
        }
    }

    @Override public Boolean craftingMode() { return menu.isCraftingMode(); }
    @Override public String title() { return "Tesseract"; }
    @Override public String status() {
        return "\nChannel · " + channel.getName() + "\n" + channel.energyAmount() + " FE · "
                + channel.fluidEntries().size() + " fluid types";
    }
    @Override public boolean hasChannels() { return !menu.isLocked() && !tile.isLocked(); }
    @Override public Boolean locked() {
        return player.getUUID().equals(menu.owner()) && menu.isLocked() == tile.isLocked() ? menu.isLocked() : null;
    }
    @Override public void toggleLock() {
        if (available() && locked() != null) menu.clickMenuButton(player, 0);
    }

    @Override public boolean available() {
        return menu.slots.size() == 145 && menu.player() == player && player.containerMenu == menu && tile.getLevel() == player.level()
                && !tile.isRemoved() && player.level().getBlockEntity(tile.getBlockPos()) == tile
                && menu.owner().equals(tile.getTerminalOwner()) && menu.canPlayerModify(player)
                && channel != null && !channel.isRemoved() && tile.getChannel() == channel;
    }

    @Override public List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        for (var stored : channel.itemEntries()) {
            var key = stored.resource();
            entries.add(new Entry() {
                public ItemStack sample() { return key.toStack(1); }
                public long count() { return stored.amount(); }
                public boolean withdraw(boolean single) {
                    if (!available() || menu.isCraftingMode() || channel.itemAmount(key) != count()) return false;
                    // Reproject the selected real entry alone, then let the mod's withdraw
                    // method perform its inventory capacity and channel checks. Restore the
                    // normal 99-entry projection even if the transfer was refused.
                    var view = menu.projected();
                    try {
                        view.refresh(new Channel.Data(channel.getName(), List.of(stored), List.of(), 0), "", (byte) 0, (byte) 1);
                        if (!key.equals(view.entry(0).item())) return false;
                        menu.withdraw(0, single ? 1 : sample().getMaxStackSize(), player);
                    } finally {
                        view.refresh(channel.data(), menu.filter(), menu.sortType(), menu.viewType());
                    }
                    return channel.itemAmount(key) < count();
                }
            });
        }
        return entries;
    }
}
