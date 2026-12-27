package org.geysermc.hydraulic.block;

import com.google.gson.GsonBuilder;
import org.geysermc.geyser.api.block.custom.component.BoxComponent;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Compact display palette for AE2. Each of the six sides is clear, a cable, or a part.
 * The optional display block is independent of the Java bus's light and water properties.
 */
final class CableShape {
    static final String GEOMETRY = "geometry.hydraulic.me_bus";
    static final int COUNT = 729; // 3^6
    static final BoxComponent CORE = new BoxComponent(-2, 6, -2, 4, 4, 4);

    enum Side {
        DOWN("down", 1, -1, 1), UP("up", 1, 1, 3),
        NORTH("north", 2, -1, 9), SOUTH("south", 2, 1, 27),
        WEST("west", 0, 1, 81), EAST("east", 0, -1, 243);

        final String name;
        final String property;
        final int axis, sign, weight;
        final BoxComponent arm, panel, stub;

        Side(String name, int axis, int sign, int weight) {
            this.name = name;
            this.property = "h_" + name;
            this.axis = axis;
            this.sign = sign;
            this.weight = weight;
            arm = box(2, 2, 8);
            stub = box(2, 2, 6);
            panel = box(6, 6, 8);
        }

        private BoxComponent box(int radius, int start, int end) {
            int[] origin = {-radius, 8 - radius, -radius};
            int[] size = {radius * 2, radius * 2, radius * 2};
            origin[axis] = (axis == 1 ? 8 : 0) + (sign == 1 ? start : -end);
            size[axis] = end - start;
            return new BoxComponent(origin[0], origin[1], origin[2], size[0], size[1], size[2]);
        }

        int value(int shape) {
            return (shape / weight) % 3;
        }

        String test(int value) {
            return "query.block_property('" + property + "') == " + value;
        }
    }

    static final Side[] SIDES = Side.values();

    private CableShape() {}

    static String condition(int shape, boolean compact) {
        var match = new StringJoiner(" && ");
        for (var side : SIDES) match.add(side.test(side.value(shape)));
        // Each of the 728 non-default permutations carries six tests in StartGame.
        String condition = match.toString();
        return compact ? PermutationTable.abbreviate(condition) : condition;
    }

    static List<BoxComponent> collision(int shape) {
        var boxes = new ArrayList<BoxComponent>();
        boxes.add(CORE);
        for (var side : SIDES) {
            switch (side.value(shape)) {
                case 1 -> boxes.add(side.arm);
                case 2 -> {
                    boxes.add(side.stub);
                    boxes.add(side.panel);
                }
            }
        }
        return boxes;
    }

    static BoxComponent selection(List<BoxComponent> boxes) {
        float x = -2, y = 6, z = -2, right = 2, up = 10, south = 2;
        for (var box : boxes) {
            x = Math.min(x, box.originX());
            y = Math.min(y, box.originY());
            z = Math.min(z, box.originZ());
            right = Math.max(right, box.originX() + box.sizeX());
            up = Math.max(up, box.originY() + box.sizeY());
            south = Math.max(south, box.originZ() + box.sizeZ());
        }
        return new BoxComponent(x, y, z, right - x, up - y, south - z);
    }

    static Map<String, String> visibility() {
        var expressions = new LinkedHashMap<String, String>();
        for (var side : SIDES) {
            expressions.put("cable_" + side.name, side.test(1));
            expressions.put("device_" + side.name, side.test(2));
        }
        return expressions;
    }

    private static Map<String, Object> ordered(Object... fields) {
        var value = new LinkedHashMap<String, Object>();
        for (int i = 0; i < fields.length; i += 2) value.put((String) fields[i], fields[i + 1]);
        return value;
    }

    private static Map<String, Object> cube(BoxComponent box, Side face) {
        var uv = new LinkedHashMap<String, Object>();
        for (var side : SIDES) {
            String material = face == null ? "wire" : face == side ? "screen" : face.axis == side.axis ? "back" : "rim";
            float w = side.axis == 0 ? box.sizeZ() : box.sizeX();
            float h = side.axis == 1 ? box.sizeZ() : box.sizeY();
            uv.put(side.name, ordered("uv", List.of(8 - w / 2, 8 - h / 2), "uv_size", List.of(w, h), "material_instance", material));
        }
        return ordered("origin", List.of(box.originX(), box.originY(), box.originZ()),
                "size", List.of(box.sizeX(), box.sizeY(), box.sizeZ()), "uv", uv);
    }

    static byte[] model() {
        var bones = new ArrayList<Map<String, Object>>();
        bones.add(ordered("name", "core", "cubes", List.of(cube(CORE, null))));
        for (var side : SIDES) {
            bones.add(ordered("name", "cable_" + side.name, "cubes", List.of(cube(side.arm, null))));
            bones.add(ordered("name", "device_" + side.name, "cubes", List.of(cube(side.stub, null), cube(side.panel, side))));
        }
        var description = ordered("identifier", GEOMETRY, "texture_width", 16, "texture_height", 16,
                "visible_bounds_width", 2, "visible_bounds_height", 2, "visible_bounds_offset", List.of(0, 0.5, 0));
        var model = ordered("format_version", "1.12.0", "minecraft:geometry", List.of(ordered("description", description, "bones", bones)));
        return new GsonBuilder().disableHtmlEscaping().create().toJson(model).getBytes(StandardCharsets.UTF_8);
    }
}
