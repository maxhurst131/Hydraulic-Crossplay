package org.geysermc.hydraulic.block;

import net.kyori.adventure.key.Key;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import team.unnamed.creative.base.CubeFace;
import team.unnamed.creative.base.Vector3Float;
import team.unnamed.creative.blockstate.Variant;
import team.unnamed.creative.model.Element;
import team.unnamed.creative.model.ElementFace;
import team.unnamed.creative.model.Model;
import team.unnamed.creative.texture.TextureUV;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Bakes the rotation of {@code uvlock} blockstate variants into a new model.
 * <p>
 * Bedrock has no uvlock, so rotating with the transformation component would also rotate
 * the textures. Instead the elements are rotated and their default UVs are recalculated
 * from the rotated bounds, which matches what uvlock does on Java.
 */
public final class UvLockBaker {
    private static final Vector3Float BLOCK_CENTER = new Vector3Float(8, 8, 8);
    private static final float UV_TOLERANCE = 0.0001f;

    /**
     * Checks whether a variant needs a baked model.
     *
     * @param variant the variant
     * @return whether the variant is both uvlocked and rotated
     */
    public static boolean needsBaking(@NotNull Variant variant) {
        return variant.uvLock() && (Math.floorMod(variant.x(), 360) != 0 || Math.floorMod(variant.y(), 360) != 0);
    }

    /**
     * Checks whether a model can be baked. Models with rotated elements aren't
     * supported, so they keep using the transformation component instead.
     *
     * @param model the stitched model
     * @return whether the model can be baked
     */
    public static boolean canBake(@NotNull Model model) {
        return !model.elements().isEmpty() && model.elements().stream().allMatch(element -> element.rotation() == null);
    }

    /**
     * Gets the key of the baked model for a model and rotation.
     *
     * @param model the original model key
     * @param x the variant X rotation
     * @param y the variant Y rotation
     * @return the key of the baked model
     */
    @NotNull
    public static Key bakedKey(@NotNull Key model, int x, int y) {
        return Key.key(model.namespace(), model.value() + "_uvlock_x" + Math.floorMod(x, 360) + "_y" + Math.floorMod(y, 360));
    }

    /**
     * Bakes a variant rotation into a model, recalculating default UVs so the textures stay locked.
     *
     * @param model the stitched model
     * @param x the variant X rotation
     * @param y the variant Y rotation
     * @return the baked model, or null if the model can't be baked
     */
    @Nullable
    public static Model bake(@NotNull Model model, int x, int y) {
        if (!canBake(model)) {
            return null;
        }

        return orient(model, x, y, true).toBuilder().key(bakedKey(model.key(), x, y)).build();
    }

    /** Move a part into its block's coordinate space before merging it with other parts. */
    static Model orient(Model model, int x, int y, boolean uvLock) {
        if (x % 360 == 0 && y % 360 == 0) return DefaultUvs.fill(model);
        int xTurns = Math.floorMod(x / 90, 4);
        int yTurns = Math.floorMod(y / 90, 4);

        List<Element> elements = new ArrayList<>(model.elements().size());
        for (Element element : model.elements()) {
            Vector3Float a = rotate(element.from(), BLOCK_CENTER, xTurns, yTurns);
            Vector3Float b = rotate(element.to(), BLOCK_CENTER, xTurns, yTurns);
            Vector3Float from = new Vector3Float(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z()));
            Vector3Float to = new Vector3Float(Math.max(a.x(), b.x()), Math.max(a.y(), b.y()), Math.max(a.z(), b.z()));

            Map<CubeFace, ElementFace> faces = new EnumMap<>(CubeFace.class);
            for (Map.Entry<CubeFace, ElementFace> entry : element.faces().entrySet()) {
                CubeFace direction = entry.getKey();
                ElementFace face = entry.getValue();
                CubeFace rotatedDirection = rotate(direction, xTurns, yTurns);
                CubeFace cullFace = face.cullFace() == null ? null : rotate(face.cullFace(), xTurns, yTurns);

                // Only default UVs are locked, custom UVs are kept as they are
                boolean defaultUv = face.uv() == null || uvEquals(face.uv(), DefaultUvs.defaultUv(direction, element.from(), element.to()));
                if (uvLock && defaultUv) {
                    faces.put(rotatedDirection, ElementFace.face(DefaultUvs.defaultUv(rotatedDirection, from, to), face.texture(), cullFace, 0, face.tintIndex()));
                } else {
                    var uv = face.uv() == null ? DefaultUvs.defaultUv(direction, element.from(), element.to()) : face.uv();
                    int twist = uvLock ? 0 : faceRotation(direction, rotatedDirection, xTurns, yTurns);
                    faces.put(rotatedDirection, ElementFace.face(uv, face.texture(), cullFace,
                            Math.floorMod(face.rotation() + twist, 360), face.tintIndex()));
                }
            }

            var result = element.toBuilder().from(from).to(to).faces(faces);
            if (element.rotation() != null) {
                var local = element.rotation();
                var pivot = rotate(local.origin(), BLOCK_CENTER, xTurns, yTurns);
                Vector3Float angle = local.rotation();
                // Conjugation by the block rotation changes the element's local rotation axes.
                // For the common single-axis case the quarter-turn mapping is exact.
                if ((angle.x() == 0 ? 0 : 1) + (angle.y() == 0 ? 0 : 1) + (angle.z() == 0 ? 0 : 1) <= 1) {
                    angle = rotate(angle, Vector3Float.ZERO, xTurns, yTurns);
                } else {
                    float radians = (float) (Math.PI / 180);
                    var basis = new Quaternionf().rotationYXZ(-y * radians, -x * radians, 0);
                    var composed = new Quaternionf(basis).rotateXYZ(angle.x() * radians, angle.y() * radians, angle.z() * radians)
                            .mul(basis.conjugate()).getEulerAnglesXYZ(new Vector3f());
                    angle = new Vector3Float(composed.x / radians, composed.y / radians, composed.z / radians);
                }
                result.rotation(local.origin(pivot).rotation(angle));
            }
            elements.add(result.build());
        }

        return model.toBuilder().elements(elements).build();
    }

    // The U/V directions follow DefaultUvs. A rotated U pointing down the new face's V
    // corresponds to a clockwise quarter-turn of the artwork on that face.
    private static int faceRotation(CubeFace old, CubeFace target, int x, int y) {
        CubeFace rotatedU = rotate(uAxis(old), x, y);
        CubeFace u = uAxis(target);
        if (rotatedU.axis() == u.axis()) return rotatedU == u ? 0 : 180;
        CubeFace v = switch (target) {
            case UP -> CubeFace.SOUTH;
            case DOWN -> CubeFace.NORTH;
            default -> CubeFace.DOWN;
        };
        return rotatedU == v ? 90 : 270;
    }

    private static CubeFace uAxis(CubeFace face) {
        return switch (face) {
            case WEST -> CubeFace.SOUTH;
            case EAST -> CubeFace.NORTH;
            case NORTH -> CubeFace.WEST;
            default -> CubeFace.EAST;
        };
    }

    /**
     * Rotates a point around a center the same way Java does: X first, then Y.
     * A quarter turn on X maps (y, z) to (z, -y), and a quarter turn on Y maps (x, z) to (-z, x).
     */
    private static Vector3Float rotate(Vector3Float vector, Vector3Float center, int xTurns, int yTurns) {
        Vector3Float v = vector.subtract(center);
        for (int i = 0; i < xTurns; i++) {
            v = new Vector3Float(v.x(), v.z(), -v.y());
        }

        for (int i = 0; i < yTurns; i++) {
            v = new Vector3Float(-v.z(), v.y(), v.x());
        }

        return v.add(center);
    }

    private static CubeFace rotate(CubeFace face, int xTurns, int yTurns) {
        Vector3Float direction = rotate(Vector3Float.ZERO.with(face.axis(), face.factor()), Vector3Float.ZERO, xTurns, yTurns);
        for (CubeFace candidate : CubeFace.values()) {
            if (direction.get(candidate.axis()) == candidate.factor()) {
                return candidate;
            }
        }

        throw new IllegalStateException("Could not rotate face " + face);
    }

    private static boolean uvEquals(TextureUV a, TextureUV b) {
        return Math.abs(a.from().x() - b.from().x()) < UV_TOLERANCE
                && Math.abs(a.from().y() - b.from().y()) < UV_TOLERANCE
                && Math.abs(a.to().x() - b.to().x()) < UV_TOLERANCE
                && Math.abs(a.to().y() - b.to().y()) < UV_TOLERANCE;
    }
}
