package org.geysermc.hydraulic.fabric.platform;

import committee.nova.mods.avaritia.common.menu.TesseractChannelMenu;
import committee.nova.mods.avaritia.common.menu.TesseractMenu;
import committee.nova.mods.avaritia.core.channel.ChannelInfo;
import committee.nova.mods.avaritia.util.StorageUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.geysermc.hydraulic.avaritia.ChannelPicker;
import org.geysermc.hydraulic.menu.ItemStorageMenu;

import java.util.ArrayList;
import java.util.List;

/** Block terminals only. Fabric stores ordinary component-free items by Java registry key. */
record Tesseract(ServerPlayer player, TesseractMenu menu) implements ItemStorageMenu {
    static ItemStorageMenu open(ServerPlayer player, AbstractContainerMenu menu) {
        if (menu instanceof TesseractChannelMenu selector) return new Picker(player, selector);
        return menu instanceof TesseractMenu main && main.tesseractTile != null ? new Tesseract(player, main) : null;
    }

    private static final class Picker extends ChannelPicker {
        Picker(ServerPlayer player, TesseractChannelMenu menu) { super(player, menu); }
        @Override public void createPrivate(String name) {
            if (available()) manager.tryAddChannel(player, name, false);
        }
        @Override public void select(Choice choice) {
            if (available()) menu.confirmChannel(player, type(choice), choice.number());
        }
        @Override public void rename(Choice choice, String name) {
            if (available() && choice.owned()) manager.renameChannel(new ChannelInfo(player.getUUID(), choice.number()), name);
        }
    }

    @Override public Boolean craftingMode() { return menu.isCraftingMode(); }
    @Override public String title() { return "Tesseract"; }
    @Override public String status() {
        return "\nChannel · " + menu.channel.getName() + "\n" + menu.channel.getRealFEAmount() + " FE · "
                + menu.channel.storageFluids.size() + " fluid types";
    }
    @Override public boolean hasChannels() { return !menu.isLocked() && !menu.tesseractTile.isLocked(); }
    @Override public Boolean locked() {
        return menu.owner.equals(player.getUUID()) && menu.isLocked() == menu.tesseractTile.isLocked() ? menu.isLocked() : null;
    }
    @Override public void toggleLock() {
        if (available() && locked() != null) menu.clickMenuButton(player, 0);
    }

    @Override
    public boolean available() {
        var tile = menu.tesseractTile;
        return menu.slots.size() == 46 && menu.player == player && player.containerMenu == menu && tile.getLevel() == player.level()
                && !tile.isRemoved() && player.level().getBlockEntity(tile.getBlockPos()) == tile
                && menu.owner.equals(tile.getOwner()) && (!tile.isLocked() || player.getUUID().equals(menu.owner))
                && menu.channelOwner.equals(tile.getChannelOwner()) && menu.channelID == tile.getChannelID()
                && !menu.channel.isRemoved() && menu.channel == tile.getChannel();
    }

    @Override
    public List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        menu.channel.storageItems.forEach((key, count) -> {
            ItemStack sample = new ItemStack(StorageUtils.getItem(key));
            entries.add(new Entry() {
                public ItemStack sample() { return sample; }
                public long count() { return count; }
                public boolean withdraw(boolean single) {
                    if (!available() || menu.isCraftingMode() || menu.channel.getRealItemAmount(key) != count) return false;
                    if (single) menu.onRightShiftDummySlot("item", key);
                    else menu.onLeftShiftDummySlot("item", key);
                    return menu.channel.getRealItemAmount(key) < count;
                }
            });
        });
        return entries;
    }
}
