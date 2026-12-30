package org.geysermc.hydraulic.item;

import net.kyori.adventure.key.Key;
import org.geysermc.hydraulic.block.DefaultUvs;
import org.geysermc.hydraulic.pack.ModelAssets;
import org.geysermc.hydraulic.util.ImageUtil;
import team.unnamed.creative.base.CubeFace;
import team.unnamed.creative.base.Vector3Float;
import team.unnamed.creative.metadata.animation.AnimationMeta;
import team.unnamed.creative.model.Element;
import team.unnamed.creative.model.ElementFace;
import team.unnamed.creative.model.ElementRotation;
import team.unnamed.creative.model.ItemTransform;
import team.unnamed.creative.model.Model;
import team.unnamed.creative.model.ModelTexture;
import team.unnamed.creative.texture.Texture;
import team.unnamed.creative.texture.TextureUV;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Static inventory views of Java models, rendered headlessly from the installed assets.
 * Cuboids use the GUI camera, per-element pivots, the face UVs and a depth buffer.
 * Placed block models and interaction mappings are independent of these sprites.
 */
final class ItemIconRenderer {
    private static final int SIZE = 64;
    private static final int MAX_ELEMENTS = 1024;
    private static final Vector3Float DEFAULT_VIEW = new Vector3Float(30, 225, 0);
    private final Function<Key, Texture> textures;
    private final Map<Key, BufferedImage> images = new HashMap<>();

    ItemIconRenderer(Function<Key, Texture> textures) {
        this.textures = textures;
    }

    /** Tiny three-layer stack for internal tokens without a static texture. */
    static BufferedImage stackMarker() {
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try {
            for (int layer = 2; layer >= 0; layer--) {
                int y = 1 + layer * 3;
                int[] xPoints = {1, 7, 14, 8};
                int[] yPoints = {y + 3, y, y + 3, y + 6};
                g.setColor(new java.awt.Color(new int[]{0x92c9cf, 0x558896, 0x426071}[layer]));
                g.fillPolygon(xPoints, yPoints, 4);
                g.setColor(new java.awt.Color(0x192a3a));
                g.drawPolygon(xPoints, yPoints, 4);
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    // Neo Tinkers v42 gives material parts a single base sprite. Its client can
    // recolor this by material. The server icon is deliberately material-neutral.
    static Key materialSprite(Model model) {
        if (!model.key().namespace().equals("tconstruct") || !model.key().value().startsWith("item/")
                || !Key.key("neoforge:item/default").equals(model.parent()) || !model.elements().isEmpty()
                || !model.textures().layers().isEmpty() || model.textures().variables().size() != 1) return null;
        Key sprite = ModelAssets.resolve(ModelAssets.variables(model.textures()), "#texture");
        if (sprite == null || !sprite.namespace().equals("tconstruct") || !sprite.value().startsWith("item/tool/")
                || sprite.value().contains("..") || sprite.value().endsWith("/")) return null;
        return sprite;
    }

    BufferedImage image(Key key) {
        if (key == null) return null;
        return images.computeIfAbsent(key, id -> {
            var source = textures.apply(id);
            if (source == null) return null;
            BufferedImage image = ImageUtil.read(source.data());
            if (image == null || !source.hasMetadata()) return image;
            var animation = source.meta().meta(AnimationMeta.class);
            if (animation == null) return image;
            int side = Math.min(image.getWidth(), image.getHeight());
            int width = animation.width() > 0 ? animation.width() : side;
            int height = animation.height() > 0 ? animation.height() : side;
            return image.getSubimage(0, 0, Math.min(width, image.getWidth()), Math.min(height, image.getHeight()));
        });
    }

    static BufferedImage overlay(List<BufferedImage> layers) {
        if (layers.isEmpty()) return null;
        int side = 16;
        for (var layer : layers) side = Math.max(side, Math.max(layer.getWidth(), layer.getHeight()));
        side = Math.min(256, side);
        if (layers.size() == 1 && layers.getFirst().getWidth() == side && layers.getFirst().getHeight() == side) return layers.getFirst();
        var image = new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB);
        for (var layer : layers) {
            for (int y = 0; y < side; y++) {
                int sy = (int) ((2L * y + 1) * layer.getHeight() / (2L * side));
                for (int x = 0; x < side; x++) {
                    int sx = (int) ((2L * x + 1) * layer.getWidth() / (2L * side));
                    int src = layer.getRGB(sx, sy);
                    if ((src >>> 24) == 0) continue;
                    image.setRGB(x, y, over(src, image.getRGB(x, y)));
                }
            }
        }
        return image;
    }

    /** Straight-alpha source-over. Keep full precision through compositing, including faint tints. */
    static int over(int src, int dst) {
        int a = src >>> 24;
        if (a == 0) return dst;
        if (a == 255 || (dst >>> 24) == 0) return src;
        int top = a * 255;
        int bottom = (dst >>> 24) * (255 - a);
        int weight = top + bottom;
        int result = ((weight + 127) / 255) << 24;
        for (int shift = 0; shift < 24; shift += 8) {
            int color = top * ((src >>> shift) & 255) + bottom * ((dst >>> shift) & 255);
            result |= ((color + weight / 2) / weight) << shift;
        }
        return result;
    }

    BufferedImage render(Model model, int[] tints) {
        var vars = ModelAssets.variables(model.textures());
        var layers = model.textures().layers();
        if (!model.elements().isEmpty() && model.elements().size() <= MAX_ELEMENTS) {
            var view = cuboids(model, vars, tints);
            if (view != null) return view;
        }
        var sprites = new ArrayList<BufferedImage>();
        for (int i = 0; i < layers.size(); i++) {
            var layer = image(ModelAssets.resolve(vars, "layer" + i));
            if (layer != null) sprites.add(i < tints.length && tints[i] != -1 ? ImageUtil.tint(layer, tints[i]) : layer);
        }
        return overlay(sprites);
    }

    private BufferedImage cuboids(Model model, Map<String, ModelTexture> vars, int[] tints) {
        var gui = model.display().get(ItemTransform.Type.GUI);
        var view = gui == null ? DEFAULT_VIEW : gui.rotation();
        var scale = gui == null ? Vector3Float.ONE : gui.scale();
        var faces = new ArrayList<Quad>();
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        for (var element : model.elements()) {
            for (var entry : element.faces().entrySet()) {
                ElementFace face = entry.getValue();
                BufferedImage sprite = image(ModelAssets.resolve(vars, face.texture()));
                if (sprite == null) continue;
                var side = entry.getKey();
                Vector3Float from = element.from(), to = element.to();
                var uv = face.uv() != null ? face.uv() : DefaultUvs.defaultUv(side, from, to);
                Point origin = vertex(side, element, false, false, view, scale);
                Point right = vertex(side, element, true, false, view, scale);
                Point down = vertex(side, element, false, true, view, scale);
                Point a = right.minus(origin), b = down.minus(origin);
                var normal = a.cross(b);
                if (normal.z <= 1e-6) continue;
                double light = (-0.42 * normal.x - 0.83 * normal.y + 0.35 * normal.z) / normal.length();
                double shade = element.shade() && element.lightEmission() == 0 ? 0.67 + 0.33 * Math.clamp(light, 0, 1) : 1;
                int tint = face.tintIndex() >= 0 && face.tintIndex() < tints.length ? tints[face.tintIndex()] : -1;
                faces.add(new Quad(origin, a, b, sprite, uv, Math.floorMod(face.rotation() / 90, 4), shade, tint));
                for (var p : new Point[]{origin, right, down, right.plus(b)}) {
                    minX = Math.min(minX, p.x);
                    minY = Math.min(minY, p.y);
                    maxX = Math.max(maxX, p.x);
                    maxY = Math.max(maxY, p.y);
                }
            }
        }
        if (faces.isEmpty() || !Double.isFinite(maxX + maxY + minX + minY)) return null;
        double factor = (SIZE - 4) / Math.max(maxX - minX, maxY - minY);
        double dx = (SIZE - (maxX + minX) * factor) / 2;
        double dy = (SIZE - (maxY + minY) * factor) / 2;
        // Back to front also lets transparent overlays blend with the surfaces below.
        faces.sort(Comparator.comparingDouble(q -> q.origin.z + (q.a.z + q.b.z) * .5));
        BufferedImage target = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        double[] depth = new double[SIZE * SIZE];
        Arrays.fill(depth, Double.NEGATIVE_INFINITY);
        boolean visible = false;
        for (var face : faces) visible |= face.draw(target, depth, factor, dx, dy);
        return visible ? target : null;
    }

    private static Point vertex(CubeFace side, Element element, boolean u, boolean v, Vector3Float view, Vector3Float scale) {
        var f = element.from();
        var t = element.to();
        double x = u ? t.x() : f.x(), y = v ? f.y() : t.y(), z = u ? t.z() : f.z();
        Point point = switch (side) {
            case SOUTH -> new Point(x, y, t.z());
            case NORTH -> new Point(u ? f.x() : t.x(), y, f.z());
            case WEST -> new Point(f.x(), y, z);
            case EAST -> new Point(t.x(), y, u ? f.z() : t.z());
            case UP -> new Point(x, t.y(), v ? t.z() : f.z());
            case DOWN -> new Point(x, f.y(), v ? f.z() : t.z());
        };
        if (element.rotation() != null) point = point.about(element.rotation());
        Point p = new Point(point.x * scale.x(), point.y * scale.y(), point.z * scale.z()).rotate(view);
        return new Point(p.x, -p.y, p.z);
    }

    private record Point(double x, double y, double z) {
        Point plus(Point b) { return new Point(x + b.x, y + b.y, z + b.z); }
        Point minus(Point b) { return new Point(x - b.x, y - b.y, z - b.z); }
        Point cross(Point b) { return new Point(y * b.z - z * b.y, z * b.x - x * b.z, x * b.y - y * b.x); }
        double length() { return Math.sqrt(x * x + y * y + z * z); }

        Point about(ElementRotation rotation) {
            var centre = rotation.origin();
            var pivot = new Point(centre.x(), centre.y(), centre.z());
            var angles = rotation.rotation();
            Point result = minus(pivot).rotate(angles);
            if (rotation.rescale()) {
                double sx = sec(angles.x()), sy = sec(angles.y()), sz = sec(angles.z());
                result = new Point(result.x * sy * sz, result.y * sx * sz, result.z * sx * sy);
            }
            return result.plus(pivot);
        }

        private static double sec(float angle) {
            double c = Math.abs(Math.cos(Math.toRadians(angle)));
            return c < 0.01 ? 1 : 1 / c;
        }

        Point rotate(Vector3Float degrees) {
            double rx = Math.toRadians(degrees.x()), ry = Math.toRadians(degrees.y()), rz = Math.toRadians(degrees.z());
            double x1 = x * Math.cos(rz) - y * Math.sin(rz), y1 = x * Math.sin(rz) + y * Math.cos(rz);
            double x2 = x1 * Math.cos(ry) + z * Math.sin(ry), z2 = -x1 * Math.sin(ry) + z * Math.cos(ry);
            return new Point(x2, y1 * Math.cos(rx) - z2 * Math.sin(rx), y1 * Math.sin(rx) + z2 * Math.cos(rx));
        }
    }

    private record Quad(Point origin, Point a, Point b, BufferedImage image, TextureUV uv, int turns, double shade, int tint) {
        boolean draw(BufferedImage out, double[] depth, double scale, double dx, double dy) {
            double ox = origin.x * scale + dx, oy = origin.y * scale + dy;
            double ax = a.x * scale, ay = a.y * scale, bx = b.x * scale, by = b.y * scale;
            double det = ax * by - bx * ay;
            int left = Math.max(0, (int) Math.floor(ox + Math.min(0, ax) + Math.min(0, bx)));
            int right = Math.min(SIZE, (int) Math.ceil(ox + Math.max(0, ax) + Math.max(0, bx)));
            int top = Math.max(0, (int) Math.floor(oy + Math.min(0, ay) + Math.min(0, by)));
            int bottom = Math.min(SIZE, (int) Math.ceil(oy + Math.max(0, ay) + Math.max(0, by)));
            boolean painted = false;
            for (int y = top; y < bottom; y++) {
                for (int x = left; x < right; x++) {
                    double u = ((x + .5 - ox) * by - (y + .5 - oy) * bx) / det;
                    double v = ((y + .5 - oy) * ax - (x + .5 - ox) * ay) / det;
                    if (u < -1e-7 || u > 1.0000001 || v < -1e-7 || v > 1.0000001) continue;
                    double z = origin.z + u * a.z + v * b.z;
                    int idx = y * SIZE + x;
                    if (z < depth[idx] - 1e-6) continue;
                    for (int turn = 0; turn < turns; turn++) {
                        double oldU = u;
                        u = v;
                        v = 1 - oldU;
                    }
                    int tx = texel(uv.from().x(), uv.to().x(), u, image.getWidth());
                    int ty = texel(uv.from().y(), uv.to().y(), v, image.getHeight());
                    int src = image.getRGB(tx, ty);
                    int alpha = src >>> 24;
                    if (alpha == 0) continue;
                    int dst = alpha < 255 ? out.getRGB(x, y) : 0;
                    int background = (dst >>> 24) * (255 - alpha) / 255;
                    int color = (alpha + background) << 24;
                    for (int channel = 0; channel < 24; channel += 8) {
                        int value = (int) (((src >>> channel) & 255) * ((tint >>> channel) & 255) * shade / 255);
                        color |= ((alpha * value + background * ((dst >>> channel) & 255)) / (alpha + background)) << channel;
                    }
                    out.setRGB(x, y, color);
                    depth[idx] = z;
                    painted = true;
                }
            }
            return painted;
        }

        private static int texel(double from, double to, double offset, int size) {
            double uv = from + (to - from) * Math.clamp(offset, .000001, .999999);
            return Math.clamp((int) Math.floor((uv - Math.floor(uv)) * size), 0, size - 1);
        }
    }
}
