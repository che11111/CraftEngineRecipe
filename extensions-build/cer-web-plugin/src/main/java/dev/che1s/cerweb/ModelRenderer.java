package dev.che1s.cerweb;

import com.google.gson.JsonObject;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.*;

/** 对方块模型的各个面应用物品展示变换和各自的 UV 坐标，再正交投影到界面。 */
final class ModelRenderer {
    private static final int SIZE = 256;

    private static Point project(double[] p, double[] angles, double[] move, int canvas) {
        rotate(p, 2, angles[2]);
        rotate(p, 1, angles[1]);
        rotate(p, 0, angles[0]);
        int origin = 8;
        double rasterScale = (double) SIZE / canvas;
        return new Point((origin + p[0] + move[0]) * rasterScale,
                (origin - p[1] - move[1]) * rasterScale, p[2]);
    }

    private record Point(double x, double y, double z) {}

    private record Face(
            Point[] points,
            BufferedImage texture,
            double[] uv,
            int turn,
            double depth,
            double light,
            int tint) {}

    static BufferedImage draw(JsonObject model, PackAssets assets, int canvas, ItemTints tints) throws IOException {
        return draw(model, assets, canvas, tints, 0);
    }

    static BufferedImage draw(JsonObject model, PackAssets assets, int canvas, ItemTints tints, long tick)
            throws IOException {
        var display = model.getAsJsonObject("display");
        var gui = display == null ? null : display.getAsJsonObject("gui");
        var angles = array(gui, "rotation", 0, 0, 0);
        var scale = array(gui, "scale", 1, 1, 1);
        var move = array(gui, "translation", 0, 0, 0);
        var faces = new ArrayList<Face>();
        for (var value : model.getAsJsonArray("elements")) {
            var box = value.getAsJsonObject();
            var lo = array(box, "from", 0, 0, 0);
            var hi = array(box, "to", 16, 16, 16);
            var rot = box.getAsJsonObject("rotation");
            var fs = box.getAsJsonObject("faces");
            if (fs == null) continue;
            for (var entry : fs.entrySet()) {
                var face = entry.getValue().getAsJsonObject();
                BufferedImage texture = assets.ref(model, PackAssets.string(face, "texture", null), tick);
                if (texture == null) continue;
                String side = entry.getKey();
                int[] vertices =
                        switch (side) {
                            case "north" -> new int[] {3, 2, 0, 1};
                            case "south" -> new int[] {6, 7, 5, 4};
                            case "west" -> new int[] {2, 6, 4, 0};
                            case "east" -> new int[] {7, 3, 1, 5};
                            case "up" -> new int[] {2, 3, 7, 6};
                            case "down" -> new int[] {4, 5, 1, 0};
                            default -> null;
                        };
                if (vertices == null) continue;
                var points = new Point[4];
                for (int i = 0; i < 4; i++) {
                    int v = vertices[i];
                    double[] p = {
                        (v & 1) == 0 ? lo[0] : hi[0],
                        (v & 2) == 0 ? lo[1] : hi[1],
                        (v & 4) == 0 ? lo[2] : hi[2]
                    };
                    if (rot != null) {
                        var pivot = array(rot, "origin", 8, 8, 8);
                        for (int k = 0; k < 3; k++) p[k] -= pivot[k];
                        String axis = PackAssets.string(rot, "axis", "");
                        if (!axis.isEmpty() && rot.has("angle"))
                            rotate(p, "xyz".indexOf(axis), rot.get("angle").getAsDouble());
                        else
                            for (int k = 0; k < 3; k++)
                                if (rot.has("xyz".substring(k, k + 1)))
                                    rotate(p, k, rot.get("xyz".substring(k, k + 1)).getAsDouble());
                        for (int k = 0; k < 3; k++) p[k] += pivot[k];
                    }
                    for (int k = 0; k < 3; k++) p[k] = (p[k] - 8) * scale[k];
                    // Minecraft 的界面相机朝向 Z 轴负方向。
                    // 按 Z、Y、X 的顺序应用模型的展示旋转。
                    points[i] = project(p, angles, move, canvas);
                }
                double ax = points[1].x() - points[0].x(), ay = points[1].y() - points[0].y();
                double bx = points[3].x() - points[0].x(), by = points[3].y() - points[0].y();
                if (ax * by - ay * bx < 0.01) continue;
                double depth = Arrays.stream(points).mapToDouble(Point::z).average().orElse(0);
                double[] defaultUv =
                        switch (side) {
                            case "down" -> new double[] {lo[0], 16 - hi[2], hi[0], 16 - lo[2]};
                            case "up" -> new double[] {lo[0], lo[2], hi[0], hi[2]};
                            case "north" ->
                                    new double[] {16 - hi[0], 16 - hi[1], 16 - lo[0], 16 - lo[1]};
                            case "south" -> new double[] {lo[0], 16 - hi[1], hi[0], 16 - lo[1]};
                            case "west" -> new double[] {lo[2], 16 - hi[1], hi[2], 16 - lo[1]};
                            default ->
                                    new double[] {16 - hi[2], 16 - hi[1], 16 - lo[2], 16 - lo[1]};
                        };
                double light =
                        side.equals("up")
                                ? 1
                                : side.equals("west") || side.equals("east") ? .78 : .9;
                int turn = face.has("rotation") ? face.get("rotation").getAsInt() / 90 : 0;
                int tintIndex = face.has("tintindex") ? face.get("tintindex").getAsInt() : -1;
                faces.add(new Face(points, texture, array(face, "uv", defaultUv), turn, depth, light,
                        tints.at(tintIndex)));
            }
        }
        if (faces.isEmpty()) return null;
        faces.sort(Comparator.comparingDouble(Face::depth));
        return rasterize(faces, canvas);
    }

    static BufferedImage sprite(JsonObject model, BufferedImage texture, int canvas) {
        var display = model.getAsJsonObject("display");
        var gui = display == null ? null : display.getAsJsonObject("gui");
        if (gui == null && canvas == 16) return texture;
        var angles = array(gui, "rotation", 0, 0, 0);
        var scale = array(gui, "scale", 1, 1, 1);
        var move = array(gui, "translation", 0, 0, 0);
        var points = new Point[4];
        // 生成的物品精灵图在界面中朝南，按照模型定义的展示变换投影。
        // 精灵图和方块模型共用固定的槽位原点，放大的工作站图标也一样。
        for (int i = 0; i < points.length; i++) {
            double[] p = {(i == 1 || i == 2 ? 8 : -8) * scale[0], (i < 2 ? 8 : -8) * scale[1], 0};
            points[i] = project(p, angles, move, canvas);
        }
        return rasterize(List.of(new Face(points, texture, new double[]{0, 0, 16, 16}, 0, 0, 1, ItemTints.WHITE)), canvas);
    }

    private static BufferedImage rasterize(List<Face> faces, int canvas) {
        if (canvas == 32) fitToSlot(faces);
        var image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (var face : faces) paint(image, face);
        return image;
    }

    // 先按完整投影结果确定边界，再采样像素。较高的机器即使旋转前能放进槽位，
    // 旋转后也可能同时超出槽位和图像的范围。
    private static void fitToSlot(List<Face> faces) {
        var xs = new DoubleSummaryStatistics();
        var ys = new DoubleSummaryStatistics();
        for (Face face : faces) {
            for (Point point : face.points()) {
                xs.accept(point.x());
                ys.accept(point.y());
            }
        }
        double scale = Math.min(1, Math.min(
                SIZE / (xs.getMax() - xs.getMin()), SIZE / (ys.getMax() - ys.getMin())));
        double dx = Math.clamp(SIZE * (1 - scale) / 2, -xs.getMin() * scale,
                Math.max(-xs.getMin() * scale, SIZE - xs.getMax() * scale));
        double dy = Math.clamp(SIZE * (1 - scale) / 2, -ys.getMin() * scale,
                Math.max(-ys.getMin() * scale, SIZE - ys.getMax() * scale));
        if (scale == 1 && dx == 0 && dy == 0) return;
        for (Face face : faces) {
            Point[] points = face.points();
            for (int i = 0; i < points.length; i++) {
                Point p = points[i];
                points[i] = new Point(p.x() * scale + dx, p.y() * scale + dy, p.z());
            }
        }
    }

    private static void paint(BufferedImage image, Face face) {
        var points = face.points();
        var o = points[0];
        double ax = points[1].x - o.x,
                ay = points[1].y - o.y,
                bx = points[3].x - o.x,
                by = points[3].y - o.y;
        double det = ax * by - ay * bx;
        if (Math.abs(det) < 1e-8) return;
        int x0 =
                Math.max(
                        0,
                        (int)
                                Math.floor(
                                        Arrays.stream(points)
                                                .mapToDouble(Point::x)
                                                .min()
                                                .getAsDouble()));
        int x1 =
                Math.min(
                        image.getWidth(),
                        (int)
                                Math.ceil(
                                        Arrays.stream(points)
                                                .mapToDouble(Point::x)
                                                .max()
                                                .getAsDouble()));
        int y0 =
                Math.max(
                        0,
                        (int)
                                Math.floor(
                                        Arrays.stream(points)
                                                .mapToDouble(Point::y)
                                                .min()
                                                .getAsDouble()));
        int y1 =
                Math.min(
                        image.getHeight(),
                        (int)
                                Math.ceil(
                                        Arrays.stream(points)
                                                .mapToDouble(Point::y)
                                                .max()
                                                .getAsDouble()));
        for (int y = y0; y < y1; y++)
            for (int x = x0; x < x1; x++) {
                double dx = x + .5 - o.x, dy = y + .5 - o.y;
                double u = (dx * by - dy * bx) / det, v = (ax * dy - ay * dx) / det;
                if (u < 0 || u >= 1 || v < 0 || v >= 1) continue;
                for (int k = 0; k < face.turn(); k++) {
                    double t = u;
                    u = v;
                    v = 1 - t;
                }
                var uv = face.uv();
                var texture = face.texture();
                int tx =
                        Math.floorMod(
                                (int)
                                        Math.floor(
                                                (uv[0] + u * (uv[2] - uv[0]))
                                                        * texture.getWidth()
                                                        / 16),
                                texture.getWidth());
                int ty =
                        Math.floorMod(
                                (int)
                                        Math.floor(
                                                (uv[1] + v * (uv[3] - uv[1]))
                                                        * texture.getHeight()
                                                        / 16),
                                texture.getHeight());
                int color = texture.getRGB(tx, ty);
                if ((color >>> 24) == 0) continue;
                color = ItemTints.multiply(color, face.tint());
                double light = face.light();
                int r = (int) (((color >> 16) & 255) * light),
                        g = (int) (((color >> 8) & 255) * light),
                        b = (int) ((color & 255) * light);
                image.setRGB(x, y, (color & 0xff000000) | (r << 16) | (g << 8) | b);
            }
    }

    private static void rotate(double[] v, int axis, double degrees) {
        if (axis < 0 || degrees == 0) return;
        int a = (axis + 1) % 3, b = (axis + 2) % 3;
        double c = Math.cos(Math.toRadians(degrees)),
                s = Math.sin(Math.toRadians(degrees)),
                prev = v[a];
        v[a] = prev * c - v[b] * s;
        v[b] = prev * s + v[b] * c;
    }

    private static double[] array(JsonObject object, String key, double... fallback) {
        if (object == null || !object.has(key) || !object.get(key).isJsonArray()) return fallback;
        var a = object.getAsJsonArray(key);
        if (a.size() != fallback.length) return fallback;
        var values = new double[a.size()];
        for (int i = 0; i < values.length; i++) values[i] = a.get(i).getAsDouble();
        return values;
    }
}
