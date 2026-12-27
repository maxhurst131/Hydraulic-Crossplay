package org.geysermc.hydraulic.block;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.geysermc.geyser.api.block.custom.component.BoxComponent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Bedrock transforms the boxes with the model. Java shapes are already in world space. */
final class BedrockBoxes {
    private static final int LIMIT = 16;

    private BedrockBoxes() {}

    static BoxComponent selection(VoxelShape shape, int rotX, int rotY) {
        return shape.isEmpty() ? BoxComponent.emptyBox() : convert(unrotate(shape.bounds(), rotX, rotY), 1);
    }

    static List<BoxComponent> collision(VoxelShape shape, int rotX, int rotY) {
        List<AABB> boxes = new ArrayList<>();
        for (var world : shape.toAabbs()) {
            var local = unrotate(world, rotX, rotY);
            if (local.maxX > 0 && local.maxY > 0 && local.maxZ > 0 && local.minX < 1 && local.minY < 1.5 && local.minZ < 1) {
                boxes.add(local);
            }
        }
        // An absent component inherits the base or a full cube. Emit explicit air.
        if (boxes.isEmpty()) return List.of(BoxComponent.emptyBox());
        simplify(boxes);
        return boxes.stream().map(b -> convert(b, 1.5f)).distinct().toList();
    }

    /** Greedily merge boxes that introduce the least solid volume, only above the protocol limit. */
    private static void simplify(List<AABB> boxes) {
        // Bound the pairwise search even for unusually complex voxel meshes.
        if (boxes.size() > 64) {
            boxes.sort(Comparator.comparingDouble((AABB b) -> b.minY)
                    .thenComparingDouble(b -> b.minZ).thenComparingDouble(b -> b.minX));
            int width = Math.ceilDiv(boxes.size(), 64);
            int out = 0;
            for (int i = 0; i < boxes.size(); i += width) {
                var b = boxes.get(i);
                for (int j = i + 1; j < Math.min(i + width, boxes.size()); j++) b = b.minmax(boxes.get(j));
                boxes.set(out++, b);
            }
            boxes.subList(out, boxes.size()).clear();
        }
        while (boxes.size() > LIMIT) {
            double best = Double.POSITIVE_INFINITY;
            int first = 0, second = 1;
            for (int i = 0; i < boxes.size() - 1; i++) {
                var a = boxes.get(i);
                for (int j = i + 1; j < boxes.size(); j++) {
                    var b = boxes.get(j);
                    double cost = volume(a.minmax(b)) - volume(a) - volume(b);
                    if (cost < best) {
                        best = cost;
                        first = i;
                        second = j;
                    }
                }
            }
            boxes.set(first, boxes.get(first).minmax(boxes.remove(second)));
        }
    }

    private static double volume(AABB b) {
        return b.getXsize() * b.getYsize() * b.getZsize();
    }

    private static BoxComponent convert(AABB b, float height) {
        float left = (float) Math.clamp(1 - b.maxX, 0, 1) * 16 - 8;
        float bottom = (float) Math.clamp(b.minY, 0, height) * 16;
        float front = (float) Math.clamp(b.minZ, 0, 1) * 16 - 8;
        float right = (float) Math.clamp(1 - b.minX, 0, 1) * 16 - 8;
        float top = (float) Math.clamp(b.maxY, 0, height) * 16;
        float back = (float) Math.clamp(b.maxZ, 0, 1) * 16 - 8;
        if (right <= left || top <= bottom || back <= front) return BoxComponent.emptyBox();
        return new BoxComponent(left, bottom, front, right - left, top - bottom, back - front);
    }

    /**
     * Applies the inverse of a Java blockstate variant rotation to a box.
     * Java applies X then Y, so we undo Y first, then X.
     */
    private static AABB unrotate(AABB box, int rotX, int rotY) {
        int yTurns = Math.floorMod(rotY / 90, 4);
        for (int i = 0; i < yTurns; i++) {
            // Inverse of Java's Y+90 (x, z) -> (1 - z, x)
            box = new AABB(box.minZ, box.minY, 1 - box.maxX, box.maxZ, box.maxY, 1 - box.minX);
        }

        int xTurns = Math.floorMod(rotX / 90, 4);
        for (int i = 0; i < xTurns; i++) {
            // Inverse of Java's X+90 (y, z) -> (z, 1 - y)
            box = new AABB(box.minX, 1 - box.maxZ, box.minY, box.maxX, 1 - box.minZ, box.maxY);
        }

        return box;
    }
}
