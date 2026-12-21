package org.geysermc.hydraulic.block;

import appeng.api.implementations.parts.ICablePart;
import appeng.blockentity.networking.CableBusBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The AE2 classes are loaded only when a cable bus is present. */
final class CableParts {
    static int shape(BlockEntity entity) {
        if (!(entity instanceof CableBusBlockEntity bus) || bus.isRemoved()) return -1;
        var middle = bus.getPart(null);
        ICablePart cable = middle instanceof ICablePart center ? center : null;
        var node = middle == null ? null : middle.getGridNode();
        var connections = node == null ? null : node.getConnectedSides();
        int shape = 0;
        for (var side : CableShape.SIDES) {
            Direction facing = Direction.valueOf(side.name());
            if (bus.getPart(facing) != null) shape += 2 * side.weight;
            else if (connections != null ? connections.contains(facing) : cable != null && cable.isConnected(facing)) shape += side.weight;
        }
        return shape;
    }

    private CableParts() {}
}
