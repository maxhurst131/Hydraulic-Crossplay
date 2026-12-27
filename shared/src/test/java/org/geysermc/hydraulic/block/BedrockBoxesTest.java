package org.geysermc.hydraulic.block;

import net.minecraft.world.phys.shapes.Shapes;
import org.geysermc.geyser.api.block.custom.component.BoxComponent;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockBoxesTest {
    @Test
    void cornersStayOpen() {
        var corner = Shapes.or(Shapes.box(0, 0, 0, .25, 1, 1), Shapes.box(.25, 0, 0, 1, 1, .25));
        var result = BedrockBoxes.collision(corner, 0, 0);
        assertEquals(2, result.size());
        assertEquals(1792, result.stream().mapToDouble(b -> b.sizeX() * b.sizeY() * b.sizeZ()).sum());
        assertEquals(BoxComponent.fullBox(), BedrockBoxes.selection(corner, 0, 0));
        assertEquals(List.of(BoxComponent.emptyBox()), BedrockBoxes.collision(Shapes.empty(), 0, 0));
    }

    @Test
    void rotationAndVerticalBounds() {
        var tall = Shapes.box(0, 0, .25, .125, 2, .75);
        assertEquals(List.of(new BoxComponent(-4, 0, 6, 8, 24, 2)), BedrockBoxes.collision(tall, 0, 90));
        assertEquals(new BoxComponent(-4, 0, 6, 8, 16, 2), BedrockBoxes.selection(tall, 0, 90));
    }

    @Test
    void complexShapesFitWithinGeyserLimitWithoutDroppingBoxes() {
        var grid = Shapes.empty();
        for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) {
            grid = Shapes.or(grid, Shapes.box(x / 9d, 0, z / 9d, (x + .5) / 9, .5, (z + .5) / 9));
        }
        var result = BedrockBoxes.collision(grid, 0, 0);
        assertTrue(result.size() <= 16 && result.size() > 1);
        for (var box : grid.toAabbs()) {
            double x = 8 - 16 * box.getCenter().x, z = 16 * box.getCenter().z - 8;
            assertTrue(result.stream().anyMatch(b -> x >= b.originX() && x <= b.originX() + b.sizeX()
                    && z >= b.originZ() && z <= b.originZ() + b.sizeZ()));
        }
    }
}
