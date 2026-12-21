package org.geysermc.hydraulic.menu;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/**
 * A read-only, server-owned form for a world display without a native Java
 * menu. The player still has one menu and the usual close and range checks.
 */
abstract class FormView extends AbstractContainerMenu {
    final String id;

    FormView(int containerId, String id) {
        super(null, containerId);
        this.id = id;
    }

    abstract void show(BedrockMenu ui);

    @Override public final ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override public final void clicked(int slot, int button, ContainerInput input, Player player) {
        // Display only. There are no slots or inventory actions in this view.
    }
}
