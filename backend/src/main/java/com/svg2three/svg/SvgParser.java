package com.svg2three.svg;

import com.svg2three.scene.model.SceneDocument;
import com.svg2three.scene.model.SceneDocument.Binding;
import com.svg2three.scene.model.SceneDocument.Element;
import com.svg2three.scene.model.SceneDocument.Layer;
import com.svg2three.scene.model.SceneDocument.Point;
import com.svg2three.scene.model.SceneDocument.PointSpec;
import com.svg2three.scene.model.SceneDocument.Solid;
import com.svg2three.scene.model.SceneDocument.Stats;
import com.svg2three.scene.model.SceneDocument.Viewport;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Compiles an industrial SVG drawing into a scene description that the React
 * / Three.js client can turn into extruded geometry.
 *
 * The parser intentionally understands the metadata conventions used by the
 * sample drawings:
 *
 *   <g data-layer="pump" data-role="device" data-name="P-101 主泵"
 *      data-depth="2.4" data-elevation="0.5" data-material="metal">
 *
 * Data attributes override inferred depth, elevation, colour and animation.
 */
public final class SvgParser {

    private static final double TARGET_MAX_DIMENSION = 30.0;
    private static final int MAX_WARNINGS = 12;
    private static final int MAX_DEPTH = 18;

    private final String fallbackName;
    private final String description;
    private final List<String> warnings = new ArrayList<>();
    private final List<LayerBuilder> layerBuilders = new ArrayList<>();
    private final Map<String, PointSpec> pointSpecs = new LinkedHashMap<>();
    private final Map<String, String> gradients = new HashMap<>();
    private final Set<String> usedIds = new HashSet<>();
    private int generatedId;

    private double viewBoxX;
    private double viewBoxY;
    private double viewBoxWidth;
    private double viewBoxHeight;
    private double scale;
    private double centreX;
    private double centreY;

    private SvgParser(String fallbackName, String description) {
        this.fallbackName = fallbackName;
        this.description = description;
    }

    public static SceneDocument parse(String svg, String fallbackName, String description) {
        if (svg == null || svg.isBlank()) {
            throw new IllegalArgumentException("SVG 内容为空");
        }
        SvgParser parser = new SvgParser(fallbackName, description);
        long started = System.nanoTime();
        return parser.compile(svg, started);
    }

    private SceneDocument compile(String svg, long started) {
        Document document = parseXml(svg);
        org.w3c.dom.Element root = document.getDocumentElement();
        if (root == null || !"svg".equalsIgnoreCase(localName(root))) {
            throw new IllegalArgumentException("根节点必须是 <svg>");
        }
        if (document.getElementsByTagName("*").getLength() > 20_000) {
            throw new IllegalArgumentException("SVG 节点数量超过 20,000，请拆分后再导入");
        }

        readViewport(root);
        collectGradients(document);

        Style base = Style.defaults();
        base = base.merge(root);
        base.role = "part";
        base.elevation = 0;
        base.depth = 0.4;

        String title = firstText(root, "title");
        String displayName = !isBlank(title) ? title.trim() : fallbackName;

        LayerBuilder looseLayer = null;
        for (org.w3c.dom.Element child : childElements(root)) {
            String tag = localName(child);
            if (!"g".equals(tag)) {
                if (isMeaningful(tag)) {
                    if (looseLayer == null) {
                        looseLayer = newLayer("layer-main", "主视图", "part", "#6c8195", "painted");
                    }
                    parseNode(child, Transform2D.IDENTITY, base, looseLayer, 0);
                }
                continue;
            }
            if (isLayerGroup(child)) {
                parseLayerGroup(child, base);
            } else {
                if (looseLayer == null) {
                    looseLayer = newLayer("layer-main", "主视图", "part", "#6c8195", "painted");
                }
                parseNode(child, Transform2D.IDENTITY, base, looseLayer, 0);
            }
        }

        if (layerBuilders.isEmpty()) {
            warnings.add("SVG 中没有可转换的图形元素。请使用 rect / circle / path / line / text 等基础图元。");
        }

        List<Layer> layers = new ArrayList<>();
        int solids = 0;
        int strokes = 0;
        int labels = 0;
        int devices = 0;
        int pipes = 0;
        int valves = 0;
        int bindings = 0;
        int index = 0;
        for (LayerBuilder builder : layerBuilders) {
            List<Element> elements = List.copyOf(builder.elements);
            if (elements.isEmpty()) {
                continue;
            }
            String color = builder.color;
            if (isDeviceRole(builder.role)) {
                devices++;
            }
            for (Element element : elements) {
                switch (element.type()) {
                    case "solid" -> solids++;
                    case "stroke" -> {
                        strokes++;
                        if ("pipe".equals(element.role())) {
                            pipes++;
                        }
                    }
                    case "label" -> labels++;
                    default -> {
                    }
                }
                if ("valve".equals(element.role())) {
                    valves++;
                }
                bindings += element.bindings() == null ? 0 : element.bindings().size();
                if (color == null && element.color() != null) {
                    color = element.color();
                }
            }
            index++;
            layers.add(new Layer(
                    builder.id,
                    builder.name,
                    builder.role,
                    color,
                    builder.material,
                    elements.size(),
                    elements
            ));
        }

        int total = solids + strokes + labels;
        Stats stats = new Stats(layers.size(), solids, strokes, labels, total, devices, pipes, valves, bindings);
        Viewport viewport = new Viewport(
                round(viewBoxWidth * scale),
                round(viewBoxHeight * scale),
                round(viewBoxWidth),
                round(viewBoxHeight),
                round(scale),
                round(-viewBoxWidth * scale / 2),
                round(viewBoxWidth * scale / 2),
                round(-viewBoxHeight * scale / 2),
                round(viewBoxHeight * scale / 2)
        );

        String sceneName = isBlank(displayName) ? "工业 SVG 场景" : displayName;
        long elapsed = Math.max(0, (System.nanoTime() - started) / 1_000_000);
        return new SceneDocument(
                "scene-" + Integer.toHexString(svg.hashCode()),
                sceneName,
                description,
                Instant.now().toString(),
                viewport,
                layers,
                stats,
                List.copyOf(warnings),
                List.copyOf(pointSpecs.values()),
                elapsed
        );
    }

    private LayerBuilder newLayer(String id, String name, String role, String color, String material) {
        LayerBuilder builder = new LayerBuilder(uniqueId(id), name, role, color, material);
        layerBuilders.add(builder);
        return builder;
    }

    private void parseLayerGroup(org.w3c.dom.Element group, Style base) {
        Style style = base.merge(group);
        String layerKey = group.getAttribute("data-layer");
        String explicitRole = group.getAttribute("data-role");
        if (isBlank(explicitRole) && isRole(layerKey)) {
            style.applyRole(layerKey, group);
        }
        String fallbackId = isBlank(layerKey) ? "layer-" + (layerBuilders.size() + 1) : "layer-" + layerKey;
        String id = attributeOr(group, "id", fallbackId);
        String name = firstNonBlank(
                group.getAttribute("data-name"),
                humanise(attributeOr(group, "id", "")),
                "图层 " + (layerBuilders.size() + 1)
        );
        String color = firstNonBlank(group.getAttribute("data-color"), palette(style.role));
        String material = firstNonBlank(style.material, materialForRole(style.role));
        LayerBuilder layer = newLayer(id, name, style.role, color, material);
        Transform2D transform = TransformParser.parse(group.getAttribute("transform"));
        parseChildren(group, transform, style, layer, 0);
    }

    private void parseChildren(org.w3c.dom.Element parent, Transform2D transform,
                               Style style, LayerBuilder layer, int depth) {
        for (org.w3c.dom.Element child : childElements(parent)) {
            parseNode(child, transform, style, layer, depth + 1);
        }
    }

    private void parseNode(org.w3c.dom.Element element, Transform2D parentTransform,
                           Style parentStyle, LayerBuilder layer, int depth) {        if (depth > MAX_DEPTH) {
            warnOnce("图层嵌套过深，部分元素已忽略。");
            return;
        }
        String tag = localName(element);
        if (!isMeaningful(tag)) {
            return;
        }
        Transform2D transform = parentTransform.multiply(TransformParser.parse(element.getAttribute("transform")));
        Style style = parentStyle.merge(element);
        if (style.hidden) {
            return;
        }

        if ("g".equals(tag) || "a".equals(tag)) {
            for (org.w3c.dom.Element child : childElements(element)) {
                parseNode(child, transform, style, layer, depth + 1);
            }
            return;
        }
        if (style.label && "text".equals(tag)) {
            parseText(element, transform, style, layer);
            return;
        }

        switch (tag) {
            case "rect" -> parseRect(element, transform, style, layer);
            case "circle" -> parseEllipseLike(element, transform, style, layer, true);
            case "ellipse" -> parseEllipseLike(element, transform, style, layer, false);
            case "line" -> parseLine(element, transform, style, layer);
            case "polyline" -> parsePoly(element, transform, style, layer, false);
            case "polygon" -> parsePoly(element, transform, style, layer, true);
            case "path" -> parsePath(element, transform, style, layer);
            case "use" -> warnOnce("暂不支持 <use> 引用，请将符号展开为实际图形。");
            case "image" -> warnOnce("暂不支持位图 <image>，仅解析矢量图元。");
            case "text" -> {
                // Labels can be disabled with data-label="false"; no geometry to add.
            }
            default -> {
                // Defs, gradients, filters, metadata and foreignObject are ignored.
            }
        }
    }

    private void parseRect(org.w3c.dom.Element element, Transform2D transform, Style style, LayerBuilder layer) {
        double x = numberAttr(element, "x", 0);
        double y = numberAttr(element, "y", 0);
        double width = numberAttr(element, "width", 0);
        double height = numberAttr(element, "height", 0);
        if (width <= 0 || height <= 0) {
            return;
        }
        double rx = Math.max(0, numberAttr(element, "rx", 0));
        double ry = Math.max(0, numberAttr(element, "ry", rx));
        rx = Math.min(rx, width / 2);
        ry = Math.min(ry, height / 2);
        List<double[]> points = roundedRect(x, y, width, height, rx, ry);
        emitClosed(element, transform, style, layer, points, true);
    }

    private void parseEllipseLike(org.w3c.dom.Element element, Transform2D transform, Style style,
                                  LayerBuilder layer, boolean circle) {
        double cx = numberAttr(element, "cx", 0);
        double cy = numberAttr(element, "cy", 0);
        double rx = circle ? numberAttr(element, "r", 0) : numberAttr(element, "rx", 0);
        double ry = circle ? rx : numberAttr(element, "ry", 0);
        if (rx <= 0 || ry <= 0) {
            return;
        }
        int segments = circle ? 64 : 72;
        List<double[]> points = new ArrayList<>(segments);
        for (int i = 0; i < segments; i++) {
            double angle = Math.PI * 2 * i / segments;
            points.add(new double[]{cx + rx * Math.cos(angle), cy + ry * Math.sin(angle)});
        }
        emitClosed(element, transform, style, layer, points, true);
    }

    private void parseLine(org.w3c.dom.Element element, Transform2D transform, Style style, LayerBuilder layer) {
        double x1 = numberAttr(element, "x1", 0);
        double y1 = numberAttr(element, "y1", 0);
        double x2 = numberAttr(element, "x2", 0);
        double y2 = numberAttr(element, "y2", 0);
        List<double[]> points = List.of(new double[]{x1, y1}, new double[]{x2, y2});
        emitStroke(element, transform, style, layer, points, false);
    }

    private void parsePoly(org.w3c.dom.Element element, Transform2D transform, Style style,
                           LayerBuilder layer, boolean polygon) {
        double[] raw = TransformParser.numbers(element.getAttribute("points"));
        if (raw.length < 4) {
            return;
        }
        List<double[]> points = new ArrayList<>();
        for (int i = 0; i + 1 < raw.length; i += 2) {
            points.add(new double[]{raw[i], raw[i + 1]});
        }
        if (polygon) {
            emitClosed(element, transform, style, layer, points, true);
        } else if (style.fillSpecified && style.fill != null && !"none".equalsIgnoreCase(style.fill)) {
            emitSolid(element, transform, style, layer, List.of(points));
        } else {
            emitStroke(element, transform, style, layer, points, false);
        }
    }

    private void parsePath(org.w3c.dom.Element element, Transform2D transform, Style style, LayerBuilder layer) {
        List<List<double[]>> subpaths;
        try {
            subpaths = PathDataParser.parse(element.getAttribute("d"));
        } catch (IllegalArgumentException ex) {
            warnOnce("路径解析失败（" + safeName(element) + "）：" + ex.getMessage());
            return;
        }
        if (subpaths.isEmpty()) {
            return;
        }
        boolean hasFill = style.fill != null && !"none".equalsIgnoreCase(style.fill);
        boolean hasStroke = style.stroke != null && !"none".equalsIgnoreCase(style.stroke);
        boolean filled = hasFill && (style.fillSpecified || !hasStroke);
        if (filled) {
            emitSolid(element, transform, style, layer, subpaths);
        } else if (hasStroke) {
            int index = 1;
            for (List<double[]> subpath : subpaths) {
                if (subpath.size() < 2) {
                    continue;
                }
                boolean closed = isClosed(subpath);
                List<double[]> clean = closed ? stripClosingPoint(subpath) : subpath;
                emitStroke(element, transform, style, layer, clean, closed, index++);
            }
        }
    }

    private void emitClosed(org.w3c.dom.Element element, Transform2D transform, Style style,
                            LayerBuilder layer, List<double[]> points, boolean closed) {
        boolean hasFill = style.fill != null && !"none".equalsIgnoreCase(style.fill);
        boolean hasStroke = style.stroke != null && !"none".equalsIgnoreCase(style.stroke);
        if (hasFill) {
            emitSolid(element, transform, style, layer, List.of(points));
        } else if (hasStroke) {
            emitStroke(element, transform, style, layer, points, closed);
        }
    }

    private void emitSolid(org.w3c.dom.Element element, Transform2D transform, Style style,
                           LayerBuilder layer, List<List<double[]>> subpaths) {
        Paint paint = resolvePaint(style.fill);
        if (paint == null) {
            return;
        }
        List<Contour> contours = new ArrayList<>();
        for (List<double[]> subpath : subpaths) {
            if (subpath.size() < 3) {
                continue;
            }
            List<double[]> clean = stripClosingPoint(subpath);
            if (clean.size() < 3) {
                continue;
            }
            double area = Math.abs(signedArea(clean));
            if (area < 0.05) {
                continue;
            }
            contours.add(new Contour(clean, area));
        }
        if (contours.isEmpty()) {
            return;
        }
        List<Solid> solids = buildSolids(contours, transform);
        if (solids.isEmpty()) {
            return;
        }
        double opacity = clamp(style.opacity * style.fillOpacity * paint.alpha, 0, 1);
        if (opacity <= 0.01) {
            return;
        }
        String color = paint.hex;
        String material = material(style);
        double depth = Math.max(0.02, style.depth);
        String name = safeName(element, style);
        String role = style.role == null ? "part" : style.role;
        Map<String, Binding> bindings = buildBindings(style);
        layer.elements.add(new Element(
                uniqueId(safeId(element, "solid")),
                name,
                "solid",
                solids,
                null,
                null,
                null,
                null,
                round(depth),
                round(style.elevation),
                color,
                ColorSupport.lighten(color, "metal".equals(material) ? 0.14 : 0.1),
                material,
                round(opacity),
                0,
                true,
                style.flow,
                style.spin,
                style.status,
                role,
                bindings
        ));
        layer.material = layer.material == null ? material : layer.material;
    }

    private void emitStroke(org.w3c.dom.Element element, Transform2D transform, Style style,
                            LayerBuilder layer, List<double[]> points, boolean closed) {
        emitStroke(element, transform, style, layer, points, closed, 0);
    }

    private void emitStroke(org.w3c.dom.Element element, Transform2D transform, Style style,
                            LayerBuilder layer, List<double[]> points, boolean closed, int part) {
        if (points.size() < 2) {
            return;
        }
        Paint paint = resolvePaint(style.stroke);
        if (paint == null) {
            return;
        }
        double opacity = clamp(style.opacity * style.strokeOpacity * paint.alpha, 0, 1);
        if (opacity <= 0.01) {
            return;
        }
        List<Point> world = new ArrayList<>(points.size());
        for (double[] point : points) {
            world.add(toWorld(transform, point[0], point[1]));
        }
        if (world.size() < 2) {
            return;
        }
        double radius = clamp(style.strokeWidth * scale * 0.72, 0.035, 0.5);
        String color = paint.hex;
        String role = style.role == null ? "part" : style.role;
        String id = uniqueId(safeId(element, "stroke") + (part > 0 ? "-" + part : ""));
        double elevation = style.elevation + Math.min(0.05, radius * 0.2);
        Map<String, Binding> bindings = buildBindings(style);
        layer.elements.add(new Element(
                id,
                safeName(element, style),
                "stroke",
                null,
                world,
                null,
                null,
                null,
                0,
                round(elevation),
                color,
                ColorSupport.lighten(color, 0.18),
                material(style),
                round(opacity),
                round(radius),
                closed,
                style.flow || "pipe".equals(role),
                style.spin,
                style.status,
                role,
                bindings
        ));
        if (layer.color == null) {
            layer.color = color;
        }
    }

    private void parseText(org.w3c.dom.Element element, Transform2D transform, Style style, LayerBuilder layer) {
        String text = normaliseText(element.getTextContent());
        if (isBlank(text)) {
            return;
        }
        if (text.length() > 80) {
            text = text.substring(0, 78) + "…";
        }
        double x = numberAttr(element, "x", 0);
        double y = numberAttr(element, "y", 0);
        Point world = toWorld(transform, x, y);
        Paint paint = resolvePaint(style.fill);
        String color = paint == null ? "#d9e4ec" : paint.hex;
        double fontSize = Math.max(0.1, style.fontSize * scale);
        double elevation = style.elevationExplicit
                ? style.elevation
                : style.elevation + style.depth + 0.3;
        String align = style.textAnchor == null ? "start" : style.textAnchor;
        Map<String, Binding> bindings = buildBindings(style);
        layer.elements.add(Element.labelled(
                uniqueId(safeId(element, "label")),
                safeName(element, style),
                text,
                world.x(),
                world.y(),
                round(fontSize),
                align,
                round(elevation),
                color,
                style.role,
                style.status,
                bindings
        ));
    }

    private Map<String, Binding> buildBindings(Style style) {
        Map<String, Binding> bindings = new LinkedHashMap<>();
        addBinding(bindings, style, "color", style.bindColor, null, style.colorMap);
        addBinding(bindings, style, "visible", style.bindVisible, null, style.visibleMap);
        addBinding(bindings, style, "text", style.bindText,
                isBlank(style.textFormat) ? "{value}" : style.textFormat, style.textMap);
        addBinding(bindings, style, "status", style.bindStatus, null, style.statusMap);
        addBinding(bindings, style, "spin", style.bindSpin, null, null);
        addBinding(bindings, style, "flow", style.bindFlow, null, null);
        addBinding(bindings, style, "level", style.bindLevel, null, null);
        addBinding(bindings, style, "angle", style.bindAngle, null, style.angleMap);
        addBinding(bindings, style, "opacity", style.bindOpacity, null, null);
        return bindings;
    }

    private void addBinding(Map<String, Binding> bindings, Style style, String property, String tag,
                            String format, Map<String, String> valueMap) {
        if (isBlank(tag)) {
            return;
        }
        Map<String, String> map = valueMap == null || valueMap.isEmpty()
                ? null
                : new LinkedHashMap<>(valueMap);
        Binding binding = new Binding(
                tag.trim(),
                format,
                map,
                style.rangeExplicit ? style.rangeMin : null,
                style.rangeExplicit ? style.rangeMax : null
        );
        bindings.put(property, binding);
        registerPoint(binding, style, property);
    }

    private void registerPoint(Binding binding, Style style, String property) {
        String tag = binding.tag();
        PointSpec existing = pointSpecs.get(tag);
        LinkedHashSet<String> states = new LinkedHashSet<>();
        if (existing != null && existing.states() != null) {
            states.addAll(existing.states());
        }
        if (binding.valueMap() != null) {
            for (String key : binding.valueMap().keySet()) {
                if (!looksLikeRange(key)) {
                    states.add(key);
                }
            }
        }

        Object fallbackDefault = defaultPointValue(property);
        Object defaultValue;
        if (style.pointDefaultExplicit) {
            defaultValue = style.pointDefault;
        } else if (existing != null && existing.defaultValue() != null) {
            defaultValue = existing.defaultValue();
        } else {
            defaultValue = fallbackDefault;
        }

        String inferredType = inferPointType(defaultValue, states);
        String type;
        if (!isBlank(style.pointType)) {
            type = style.pointType;
        } else if (style.pointDefaultExplicit) {
            type = inferredType;
        } else if (existing != null && !isBlank(existing.type())) {
            type = existing.type();
        } else {
            type = inferredType;
        }

        String label = firstNonBlank(style.pointLabel,
                existing == null ? null : existing.label(), tag);
        String unit = firstNonBlank(style.pointUnit,
                existing == null ? null : existing.unit(), "");
        Double min = binding.min();
        Double max = binding.max();
        if (min == null && existing != null) {
            min = existing.min();
        }
        if (max == null && existing != null) {
            max = existing.max();
        }
        if (min == null && "level".equals(property)) {
            min = 0.0;
        }
        if (max == null && "level".equals(property)) {
            max = 100.0;
        }

        pointSpecs.put(tag, new PointSpec(
                tag,
                label,
                type,
                unit,
                defaultValue,
                min,
                max,
                List.copyOf(states)
        ));
    }

    private static boolean looksLikeRange(String key) {
        return key != null && key.contains("..");
    }

    private static Object defaultPointValue(String property) {
        return switch (property) {
            case "opacity" -> 100.0;
            case "text", "level", "angle" -> 0.0;
            default -> false;
        };
    }

    private static String inferPointType(Object defaultValue, Set<String> states) {
        if (defaultValue instanceof Boolean) {
            return "boolean";
        }
        if (defaultValue instanceof Number) {
            return "number";
        }
        if (states.isEmpty()) {
            return "string";
        }
        boolean allBoolean = states.stream().allMatch(value ->
                "true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value));
        if (allBoolean) {
            return "boolean";
        }
        boolean allNumeric = states.stream().allMatch(value -> {
            try {
                Double.parseDouble(value);
                return true;
            } catch (NumberFormatException ex) {
                return false;
            }
        });
        return allNumeric ? "number" : "string";
    }

    private List<Solid> buildSolids(List<Contour> contours, Transform2D transform) {
        List<Contour> sorted = new ArrayList<>(contours);
        sorted.sort(Comparator.comparingDouble((Contour c) -> c.area).reversed());
        for (Contour contour : sorted) {
            double[] probe = interiorPoint(contour.points);
            Contour parent = null;
            for (Contour other : sorted) {
                if (other == contour || other.area <= contour.area) {
                    continue;
                }
                if (pointInPolygon(probe[0], probe[1], other.points)) {
                    if (parent == null || other.area < parent.area) {
                        parent = other;
                    }
                }
            }
            contour.parent = parent;
        }

        Map<Contour, List<Contour>> holes = new LinkedHashMap<>();
        List<Contour> outers = new ArrayList<>();
        for (Contour contour : sorted) {
            if (contour.parent == null) {
                outers.add(contour);
                holes.put(contour, new ArrayList<>());
            }
        }
        for (Contour contour : sorted) {
            if (contour.parent == null) {
                continue;
            }
            Contour outer = contour.parent;
            while (outer.parent != null) {
                outer = outer.parent;
            }
            holes.computeIfAbsent(outer, key -> new ArrayList<>()).add(contour);
        }

        List<Solid> solids = new ArrayList<>();
        for (Contour outer : outers) {
            List<Point> outerPoints = toWorld(transform, outer.points);
            if (outerPoints.size() < 3) {
                continue;
            }
            List<List<Point>> holePoints = new ArrayList<>();
            for (Contour hole : holes.getOrDefault(outer, List.of())) {
                List<Point> converted = toWorld(transform, hole.points);
                if (converted.size() >= 3) {
                    holePoints.add(converted);
                }
            }
            solids.add(new Solid(outerPoints, holePoints));
        }
        return solids;
    }

    private Point toWorld(Transform2D transform, double x, double y) {
        double[] p = transform.apply(x, y);
        return new Point(
                round((p[0] - centreX) * scale),
                round((centreY - p[1]) * scale)
        );
    }

    private List<Point> toWorld(Transform2D transform, List<double[]> points) {
        List<Point> result = new ArrayList<>(points.size());
        Point previous = null;
        for (double[] p : points) {
            Point next = toWorld(transform, p[0], p[1]);
            if (previous == null || Math.abs(previous.x() - next.x()) > 1e-5
                    || Math.abs(previous.y() - next.y()) > 1e-5) {
                result.add(next);
                previous = next;
            }
        }
        if (result.size() > 1) {
            Point first = result.get(0);
            Point last = result.get(result.size() - 1);
            if (Math.abs(first.x() - last.x()) < 1e-5 && Math.abs(first.y() - last.y()) < 1e-5) {
                result.remove(result.size() - 1);
            }
        }
        return result;
    }

    private void readViewport(org.w3c.dom.Element root) {
        double width = numberAttr(root, "width", 0);
        double height = numberAttr(root, "height", 0);
        String viewBox = root.getAttribute("viewBox");
        if (!isBlank(viewBox)) {
            double[] values = TransformParser.numbers(viewBox);
            if (values.length >= 4 && values[2] > 0 && values[3] > 0) {
                viewBoxX = values[0];
                viewBoxY = values[1];
                viewBoxWidth = values[2];
                viewBoxHeight = values[3];
            }
        }
        if (viewBoxWidth <= 0 || viewBoxHeight <= 0) {
            if (width > 0 && height > 0) {
                viewBoxX = 0;
                viewBoxY = 0;
                viewBoxWidth = width;
                viewBoxHeight = height;
            } else {
                viewBoxX = 0;
                viewBoxY = 0;
                viewBoxWidth = 1200;
                viewBoxHeight = 800;
                warnOnce("SVG 缺少有效的 viewBox / width / height，已按 1200×800 处理。");
            }
        }
        if (width > 0 && height > 0 && width != viewBoxWidth && height != viewBoxHeight) {
            // The scene preserves the viewBox aspect; the browser preview uses intrinsic size.
        }
        scale = TARGET_MAX_DIMENSION / Math.max(viewBoxWidth, viewBoxHeight);
        centreX = viewBoxX + viewBoxWidth / 2;
        centreY = viewBoxY + viewBoxHeight / 2;
    }

    private void collectGradients(Document document) {
        NodeList gradientNodes = document.getElementsByTagName("*");
        for (int i = 0; i < gradientNodes.getLength(); i++) {
            Node node = gradientNodes.item(i);
            if (!(node instanceof org.w3c.dom.Element element)) {
                continue;
            }
            String tag = localName(element);
            if (!"linearGradient".equals(tag) && !"radialGradient".equals(tag)) {
                continue;
            }
            String id = element.getAttribute("id");
            if (isBlank(id)) {
                continue;
            }
            List<double[]> stops = new ArrayList<>();
            NodeList children = element.getChildNodes();
            for (int j = 0; j < children.getLength(); j++) {
                if (children.item(j) instanceof org.w3c.dom.Element stop
                        && "stop".equals(localName(stop))) {
                    String stopColor = stop.getAttribute("stop-color");
                    if (isBlank(stopColor)) {
                        stopColor = styleValue(stop.getAttribute("style"), "stop-color");
                    }
                    ColorSupport.Rgba rgba = ColorSupport.parse(stopColor);
                    if (rgba != null) {
                        stops.add(new double[]{rgba.r(), rgba.g(), rgba.b()});
                    }
                }
            }
            if (!stops.isEmpty()) {
                double r = 0;
                double g = 0;
                double b = 0;
                for (double[] stop : stops) {
                    r += stop[0];
                    g += stop[1];
                    b += stop[2];
                }
                int count = stops.size();
                gradients.put(id, String.format(Locale.ROOT, "#%02x%02x%02x",
                        Math.round(r / count), Math.round(g / count), Math.round(b / count)));
            }
        }
    }

    private Paint resolvePaint(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty() || "none".equalsIgnoreCase(value) || "transparent".equalsIgnoreCase(value)) {
            return null;
        }
        if (value.startsWith("url(")) {
            int start = value.indexOf('#');
            int end = value.indexOf(')', start + 1);
            if (start >= 0 && end > start) {
                String id = value.substring(start + 1, end).trim();
                String gradient = gradients.get(id);
                if (gradient != null) {
                    return new Paint(gradient, 1);
                }
            }
            return null;
        }
        ColorSupport.Rgba rgba = ColorSupport.parse(value);
        if (rgba == null) {
            return null;
        }
        return new Paint(rgba.hex(), rgba.a());
    }

    private String material(Style style) {
        return firstNonBlank(style.material, materialForRole(style.role), "painted");
    }

    private static String materialForRole(String role) {
        if (role == null) {
            return "painted";
        }
        return switch (role) {
            case "device", "tank", "frame", "detail" -> "metal";
            case "pipe" -> "metal";
            case "valve" -> "painted";
            case "glow" -> "emissive";
            case "glass" -> "glass";
            case "rubber" -> "rubber";
            default -> "painted";
        };
    }

    private static double defaultDepth(String role) {
        if (role == null) {
            return 0.45;
        }
        return switch (role) {
            case "base", "floor" -> 0.45;
            case "panel" -> 0.25;
            case "frame" -> 0.22;
            case "pipe" -> 0.45;
            case "valve" -> 1.0;
            case "device", "motor" -> 2.1;
            case "tank" -> 2.6;
            case "detail" -> 0.55;
            case "accent" -> 0.12;
            case "glow" -> 0.08;
            case "glass" -> 0.4;
            case "rubber" -> 0.3;
            default -> 0.45;
        };
    }

    private static double defaultElevation(String role) {
        if (role == null) {
            return 0.3;
        }
        return switch (role) {
            case "base", "floor", "panel" -> 0;
            case "frame" -> 0.4;
            case "pipe" -> 1.15;
            case "valve" -> 1.7;
            case "device", "motor", "tank" -> 0.5;
            case "detail" -> 2.35;
            case "accent" -> 0.55;
            case "glow" -> 1.6;
            case "glass" -> 0.6;
            case "rubber" -> 0.1;
            default -> 0.3;
        };
    }

    private static boolean isDeviceRole(String role) {
        return "device".equals(role) || "motor".equals(role) || "tank".equals(role);
    }

    private static boolean isRole(String role) {
        if (role == null) {
            return false;
        }
        return switch (role.toLowerCase(Locale.ROOT)) {
            case "base", "floor", "panel", "frame", "pipe", "valve", "device", "motor",
                 "tank", "detail", "accent", "glow", "glass", "rubber", "part" -> true;
            default -> false;
        };
    }

    private static String palette(String role) {
        if (role == null) {
            return "#698096";
        }
        return switch (role) {
            case "base", "floor" -> "#33475b";
            case "panel" -> "#243445";
            case "frame" -> "#6f879a";
            case "pipe" -> "#86a6b8";
            case "valve" -> "#e0a33a";
            case "device", "motor" -> "#6f8fa3";
            case "tank" -> "#5b7f93";
            case "detail" -> "#b8c7d2";
            case "accent" -> "#e9b44c";
            case "glow" -> "#49d6c2";
            case "glass" -> "#79c8d8";
            case "rubber" -> "#2e3d4c";
            default -> "#698096";
        };
    }

    private static String inferRole(String id, String className) {
        String key = ((id == null ? "" : id) + " " + (className == null ? "" : className))
                .toLowerCase(Locale.ROOT);
        if (key.isBlank()) {
            return null;
        }
        String[][] mappings = {
                {"valve", "valve", "阀", "gate"},
                {"tank", "tank", "储罐", "罐"},
                {"pipe", "pipe", "pipeline", "管道", "管"},
                {"motor", "motor", "电机"},
                {"device", "pump", "device", "machine", "cabinet", "pump", "泵", "机", "柜", "设备"},
                {"frame", "frame", "bracket", "支架", "结构"},
                {"glow", "glow", "led", "lamp", "light", "指示", "灯"},
                {"accent", "accent", "stripe", "warning", "警示", "标识"},
                {"detail", "detail", "bolt", "screw", "impeller", "roller", "细节", "叶轮"},
                {"base", "base", "plate", "floor", "底", "基础"},
                {"panel", "panel", "面板", "控制屏"}
        };
        for (String[] mapping : mappings) {
            String role = mapping[0];
            for (int i = 1; i < mapping.length; i++) {
                if (key.contains(mapping[i])) {
                    return role;
                }
            }
        }
        return null;
    }

    private static boolean isLayerGroup(org.w3c.dom.Element element) {
        if (element.hasAttribute("data-layer")) {
            return true;
        }
        String className = element.getAttribute("class").toLowerCase(Locale.ROOT);
        return className.contains("layer") || className.contains("图层");
    }

    private static boolean isMeaningful(String tag) {
        return switch (tag) {
            case "g", "a", "rect", "circle", "ellipse", "line", "polyline", "polygon",
                 "path", "text", "use", "image" -> true;
            default -> false;
        };
    }

    private static List<double[]> roundedRect(double x, double y, double w, double h, double rx, double ry) {
        if (rx <= 0 || ry <= 0) {
            return List.of(
                    new double[]{x, y},
                    new double[]{x + w, y},
                    new double[]{x + w, y + h},
                    new double[]{x, y + h}
            );
        }
        List<double[]> points = new ArrayList<>();
        int steps = 8;
        points.add(new double[]{x + rx, y});
        points.add(new double[]{x + w - rx, y});
        corner(points, x + w - rx, y + ry, rx, ry, -Math.PI / 2, 0, steps);
        points.add(new double[]{x + w, y + h - ry});
        corner(points, x + w - rx, y + h - ry, rx, ry, 0, Math.PI / 2, steps);
        points.add(new double[]{x + rx, y + h});
        corner(points, x + rx, y + h - ry, rx, ry, Math.PI / 2, Math.PI, steps);
        points.add(new double[]{x, y + ry});
        corner(points, x + rx, y + ry, rx, ry, Math.PI, Math.PI * 1.5, steps);
        return points;
    }

    private static void corner(List<double[]> points, double cx, double cy, double rx, double ry,
                               double start, double end, int steps) {
        for (int i = 1; i <= steps; i++) {
            double angle = start + (end - start) * i / steps;
            points.add(new double[]{cx + rx * Math.cos(angle), cy + ry * Math.sin(angle)});
        }
    }

    private static double signedArea(List<double[]> points) {
        double sum = 0;
        for (int i = 0; i < points.size(); i++) {
            double[] p = points.get(i);
            double[] q = points.get((i + 1) % points.size());
            sum += p[0] * q[1] - q[0] * p[1];
        }
        return sum / 2;
    }

    private static double[] interiorPoint(List<double[]> points) {
        double x = 0;
        double y = 0;
        for (double[] p : points) {
            x += p[0];
            y += p[1];
        }
        return new double[]{x / points.size(), y / points.size()};
    }

    private static boolean pointInPolygon(double x, double y, List<double[]> polygon) {
        boolean inside = false;
        for (int i = 0, j = polygon.size() - 1; i < polygon.size(); j = i++) {
            double xi = polygon.get(i)[0];
            double yi = polygon.get(i)[1];
            double xj = polygon.get(j)[0];
            double yj = polygon.get(j)[1];
            boolean intersect = ((yi > y) != (yj > y))
                    && (x < (xj - xi) * (y - yi) / ((yj - yi) == 0 ? 1e-12 : (yj - yi)) + xi);
            if (intersect) {
                inside = !inside;
            }
        }
        return inside;
    }

    private static boolean isClosed(List<double[]> points) {
        if (points.size() < 3) {
            return false;
        }
        double[] first = points.get(0);
        double[] last = points.get(points.size() - 1);
        return Math.abs(first[0] - last[0]) < 1e-6 && Math.abs(first[1] - last[1]) < 1e-6;
    }

    private static List<double[]> stripClosingPoint(List<double[]> points) {
        if (isClosed(points)) {
            return new ArrayList<>(points.subList(0, points.size() - 1));
        }
        return points;
    }

    private String safeName(org.w3c.dom.Element element, Style style) {
        String name = element.getAttribute("data-name");
        if (!isBlank(name)) {
            return name;
        }
        name = element.getAttribute("id");
        if (!isBlank(name)) {
            return humanise(name);
        }
        if (style != null && !isBlank(style.name)) {
            return style.name;
        }
        return switch (localName(element)) {
            case "text" -> "标注";
            case "path" -> "路径";
            case "rect" -> "矩形";
            case "circle" -> "圆形";
            case "ellipse" -> "椭圆";
            case "line" -> "管线";
            case "polyline" -> "折线";
            case "polygon" -> "多边形";
            default -> "图元";
        };
    }

    private String safeName(org.w3c.dom.Element element) {
        return safeName(element, null);
    }

    private String safeId(org.w3c.dom.Element element, String fallback) {
        String id = element.getAttribute("id");
        if (isBlank(id)) {
            id = element.getAttribute("data-key");
        }
        if (isBlank(id)) {
            id = fallback + "-" + (++generatedId);
        }
        return id.replaceAll("[^A-Za-z0-9_-]", "-");
    }

    private String uniqueId(String candidate) {
        String base = isBlank(candidate) ? "node-" + (++generatedId) : candidate;
        String id = base;
        int suffix = 2;
        while (!usedIds.add(id)) {
            id = base + "-" + suffix++;
        }
        return id;
    }

    private void warnOnce(String message) {
        if (warnings.size() < MAX_WARNINGS && !warnings.contains(message)) {
            warnings.add(message);
        }
    }

    private static String firstText(org.w3c.dom.Element root, String tag) {
        NodeList nodes = root.getElementsByTagName(tag);
        return nodes.getLength() == 0 ? null : nodes.item(0).getTextContent();
    }

    private static String normaliseText(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("\\s+", " ").trim();
    }

    private static String humanise(String value) {
        if (isBlank(value)) {
            return "";
        }
        String cleaned = value.replace('-', ' ').replace('_', ' ').trim();
        if (cleaned.length() > 1) {
            return Character.toUpperCase(cleaned.charAt(0)) + cleaned.substring(1);
        }
        return cleaned;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (!isBlank(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String attributeOr(org.w3c.dom.Element element, String name, String fallback) {
        String value = element.getAttribute(name);
        return isBlank(value) ? fallback : value;
    }

    private static double numberAttr(org.w3c.dom.Element element, String name, double fallback) {
        String value = element.getAttribute(name);
        if (isBlank(value)) {
            return fallback;
        }
        try {
            double parsed = Double.parseDouble(value.trim()
                    .replace("px", "")
                    .replace("pt", "")
                    .replace("mm", "")
                    .replace("cm", ""));
            return Double.isFinite(parsed) ? parsed : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static double round(double value) {
        if (!Double.isFinite(value)) {
            return 0;
        }
        return Math.round(value * 10000.0) / 10000.0;
    }

    private static double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    private static List<org.w3c.dom.Element> childElements(org.w3c.dom.Element parent) {
        List<org.w3c.dom.Element> result = new ArrayList<>();
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof org.w3c.dom.Element element) {
                result.add(element);
            }
        }
        return result;
    }

    private static String localName(Node node) {
        String name = node.getLocalName();
        if (name == null) {
            name = node.getNodeName();
        }
        int colon = name.indexOf(':');
        if (colon >= 0) {
            name = name.substring(colon + 1);
        }
        return name.toLowerCase(Locale.ROOT);
    }

    private static Document parseXml(String svg) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new ErrorHandler() {
                @Override
                public void warning(SAXParseException exception) {
                    // Ignore non-fatal XML warnings; malformed documents fail below.
                }

                @Override
                public void error(SAXParseException exception) throws SAXException {
                    throw exception;
                }

                @Override
                public void fatalError(SAXParseException exception) throws SAXException {
                    throw exception;
                }
            });
            return builder.parse(new InputSource(new StringReader(svg)));
        } catch (Exception ex) {
            throw new IllegalArgumentException("SVG 解析失败：" + ex.getMessage(), ex);
        }
    }

    private static String styleValue(String style, String key) {
        if (isBlank(style)) {
            return null;
        }
        for (String part : style.split(";")) {
            int colon = part.indexOf(':');
            if (colon > 0 && key.equalsIgnoreCase(part.substring(0, colon).trim())) {
                return part.substring(colon + 1).trim();
            }
        }
        return null;
    }

    private record Paint(String hex, double alpha) {
    }

    private static final class Contour {
        private final List<double[]> points;
        private final double area;
        private Contour parent;

        private Contour(List<double[]> points, double area) {
            this.points = points;
            this.area = area;
        }
    }

    private static final class LayerBuilder {
        private final String id;
        private final String name;
        private final String role;
        private String color;
        private String material;
        private final List<Element> elements = new ArrayList<>();

        private LayerBuilder(String id, String name, String role, String color, String material) {
            this.id = id;
            this.name = name;
            this.role = role;
            this.color = color;
            this.material = material;
        }
    }

    private static final class Style {
        private String fill = "#8794a3";
        private String stroke = "none";
        private double strokeWidth = 1;
        private double opacity = 1;
        private double fillOpacity = 1;
        private double strokeOpacity = 1;
        private double fontSize = 18;
        private String textAnchor = "start";
        private String role = "part";
        private String material;
        private double depth = 0.45;
        private double elevation = 0;
        private boolean elevationExplicit = false;
        private boolean fillSpecified = false;
        private boolean hidden = false;
        private boolean flow = false;
        private boolean spin = false;
        private boolean label = true;
        private String status;
        private String name;
        private String bindColor;
        private String bindVisible;
        private String bindText;
        private String bindSpin;
        private String bindFlow;
        private String bindStatus;
        private String bindLevel;
        private String bindAngle;
        private String bindOpacity;
        private Map<String, String> colorMap = new LinkedHashMap<>();
        private Map<String, String> visibleMap = new LinkedHashMap<>();
        private Map<String, String> textMap = new LinkedHashMap<>();
        private Map<String, String> statusMap = new LinkedHashMap<>();
        private Map<String, String> angleMap = new LinkedHashMap<>();
        private String textFormat;
        private boolean rangeExplicit;
        private double rangeMin = 0;
        private double rangeMax = 100;
        private String pointLabel;
        private String pointUnit;
        private String pointType;
        private Object pointDefault;
        private boolean pointDefaultExplicit;

        private Style() {
        }

        private static Style defaults() {
            return new Style();
        }

        private Style copy() {
            Style copy = new Style();
            copy.fill = fill;
            copy.stroke = stroke;
            copy.strokeWidth = strokeWidth;
            copy.opacity = opacity;
            copy.fillOpacity = fillOpacity;
            copy.strokeOpacity = strokeOpacity;
            copy.fontSize = fontSize;
            copy.textAnchor = textAnchor;
            copy.role = role;
            copy.material = material;
            copy.depth = depth;
            copy.elevation = elevation;
            copy.elevationExplicit = elevationExplicit;
            copy.fillSpecified = fillSpecified;
            copy.hidden = hidden;
            copy.flow = flow;
            copy.spin = spin;
            copy.label = label;
            copy.status = status;
            copy.name = name;
            copy.bindColor = bindColor;
            copy.bindVisible = bindVisible;
            copy.bindText = bindText;
            copy.bindSpin = bindSpin;
            copy.bindFlow = bindFlow;
            copy.bindStatus = bindStatus;
            copy.bindLevel = bindLevel;
            copy.bindAngle = bindAngle;
            copy.bindOpacity = bindOpacity;
            copy.colorMap = new LinkedHashMap<>(colorMap);
            copy.visibleMap = new LinkedHashMap<>(visibleMap);
            copy.textMap = new LinkedHashMap<>(textMap);
            copy.statusMap = new LinkedHashMap<>(statusMap);
            copy.angleMap = new LinkedHashMap<>(angleMap);
            copy.textFormat = textFormat;
            copy.rangeExplicit = rangeExplicit;
            copy.rangeMin = rangeMin;
            copy.rangeMax = rangeMax;
            copy.pointLabel = pointLabel;
            copy.pointUnit = pointUnit;
            copy.pointType = pointType;
            copy.pointDefault = pointDefault;
            copy.pointDefaultExplicit = pointDefaultExplicit;
            return copy;
        }

        private Style merge(org.w3c.dom.Element element) {
            Style style = copy();
            String fillAttr = element.getAttribute("fill");
            String strokeAttr = element.getAttribute("stroke");
            String fillOpacityAttr = element.getAttribute("fill-opacity");
            String strokeOpacityAttr = element.getAttribute("stroke-opacity");
            String opacityAttr = element.getAttribute("opacity");
            String strokeWidthAttr = element.getAttribute("stroke-width");
            String fontAttr = element.getAttribute("font-size");
            String anchorAttr = element.getAttribute("text-anchor");
            String displayAttr = element.getAttribute("display");
            String visibilityAttr = element.getAttribute("visibility");
            String colorAttr = element.getAttribute("color");
            String styleAttr = element.getAttribute("style");

            if (!isBlank(fillAttr)) {
                style.fill = fillAttr;
                style.fillSpecified = true;
            }
            if (!isBlank(strokeAttr)) {
                style.stroke = strokeAttr;
            }
            if (!isBlank(strokeWidthAttr)) {
                style.strokeWidth = parseDouble(strokeWidthAttr, style.strokeWidth);
            }
            if (!isBlank(opacityAttr)) {
                style.opacity = parseDouble(opacityAttr, style.opacity);
            }
            if (!isBlank(fillOpacityAttr)) {
                style.fillOpacity = parseDouble(fillOpacityAttr, style.fillOpacity);
            }
            if (!isBlank(strokeOpacityAttr)) {
                style.strokeOpacity = parseDouble(strokeOpacityAttr, style.strokeOpacity);
            }
            if (!isBlank(fontAttr)) {
                style.fontSize = parseDouble(fontAttr, style.fontSize);
            }
            if (!isBlank(anchorAttr)) {
                style.textAnchor = anchorAttr;
            }
            if ("none".equalsIgnoreCase(displayAttr) || "hidden".equalsIgnoreCase(visibilityAttr)) {
                style.hidden = true;
            }

            if (!isBlank(styleAttr)) {
                String fill = styleValue(styleAttr, "fill");
                if (!isBlank(fill)) {
                    style.fill = fill;
                    style.fillSpecified = true;
                }
                String stroke = styleValue(styleAttr, "stroke");
                if (!isBlank(stroke)) {
                    style.stroke = stroke;
                }
                String sw = styleValue(styleAttr, "stroke-width");
                if (!isBlank(sw)) {
                    style.strokeWidth = parseDouble(sw, style.strokeWidth);
                }
                String op = styleValue(styleAttr, "opacity");
                if (!isBlank(op)) {
                    style.opacity = parseDouble(op, style.opacity);
                }
                String fo = styleValue(styleAttr, "fill-opacity");
                if (!isBlank(fo)) {
                    style.fillOpacity = parseDouble(fo, style.fillOpacity);
                }
                String so = styleValue(styleAttr, "stroke-opacity");
                if (!isBlank(so)) {
                    style.strokeOpacity = parseDouble(so, style.strokeOpacity);
                }
                String fs = styleValue(styleAttr, "font-size");
                if (!isBlank(fs)) {
                    style.fontSize = parseDouble(fs, style.fontSize);
                }
                String ta = styleValue(styleAttr, "text-anchor");
                if (!isBlank(ta)) {
                    style.textAnchor = ta;
                }
                String display = styleValue(styleAttr, "display");
                if ("none".equalsIgnoreCase(display)) {
                    style.hidden = true;
                }
                String currentColor = styleValue(styleAttr, "color");
                if (!isBlank(currentColor)) {
                    style.fill = currentColor;
                    style.fillSpecified = true;
                }
            }

            if (!isBlank(colorAttr) && "currentColor".equalsIgnoreCase(style.fill)) {
                style.fill = colorAttr;
            }

            String roleAttr = element.getAttribute("data-role");
            if (isBlank(roleAttr)) {
                roleAttr = inferRole(element.getAttribute("id"), element.getAttribute("class"));
            }
            boolean roleChanged = !isBlank(roleAttr) && !roleAttr.equals(style.role);
            if (roleChanged) {
                style.role = roleAttr;
                if (!element.hasAttribute("data-depth")) {
                    style.depth = defaultDepth(roleAttr);
                }
                if (!element.hasAttribute("data-elevation")) {
                    style.elevation = defaultElevation(roleAttr);
                    style.elevationExplicit = false;
                }
                if (!element.hasAttribute("data-material")) {
                    style.material = materialForRole(roleAttr);
                }
            }

            String materialAttr = element.getAttribute("data-material");
            if (!isBlank(materialAttr)) {
                style.material = materialAttr;
            }
            String depthAttr = element.getAttribute("data-depth");
            if (!isBlank(depthAttr)) {
                style.depth = parseDouble(depthAttr, style.depth);
            }
            String elevationAttr = element.getAttribute("data-elevation");
            if (!isBlank(elevationAttr)) {
                style.elevation = parseDouble(elevationAttr, style.elevation);
                style.elevationExplicit = true;
            }
            String nameAttr = element.getAttribute("data-name");
            if (!isBlank(nameAttr)) {
                style.name = nameAttr;
            }
            String flowAttr = element.getAttribute("data-flow");
            if (!isBlank(flowAttr)) {
                style.flow = parseBoolean(flowAttr, style.flow);
            }
            String spinAttr = element.getAttribute("data-spin");
            if (!isBlank(spinAttr)) {
                style.spin = parseBoolean(spinAttr, style.spin);
            }
            String labelAttr = element.getAttribute("data-label");
            if (!isBlank(labelAttr)) {
                style.label = parseBoolean(labelAttr, style.label);
            }
            String statusAttr = element.getAttribute("data-status");
            if (!isBlank(statusAttr)) {
                style.status = statusAttr;
            }
            if (element.hasAttribute("data-hidden")) {
                style.hidden = parseBoolean(element.getAttribute("data-hidden"), false);
            }

            // Point-value bindings. These inherit down the SVG tree so a
            // group-level binding applies to every generated 3D element.
            String bindColorAttr = element.getAttribute("data-bind-color");
            if (!isBlank(bindColorAttr)) {
                style.bindColor = bindColorAttr.trim();
            }
            String bindVisibleAttr = element.getAttribute("data-bind-visible");
            if (!isBlank(bindVisibleAttr)) {
                style.bindVisible = bindVisibleAttr.trim();
            }
            String bindTextAttr = element.getAttribute("data-bind-text");
            if (!isBlank(bindTextAttr)) {
                style.bindText = bindTextAttr.trim();
            }
            String bindSpinAttr = element.getAttribute("data-bind-spin");
            if (!isBlank(bindSpinAttr)) {
                style.bindSpin = bindSpinAttr.trim();
            }
            String bindFlowAttr = element.getAttribute("data-bind-flow");
            if (!isBlank(bindFlowAttr)) {
                style.bindFlow = bindFlowAttr.trim();
            }
            String bindStatusAttr = element.getAttribute("data-bind-status");
            if (!isBlank(bindStatusAttr)) {
                style.bindStatus = bindStatusAttr.trim();
            }
            String bindLevelAttr = element.getAttribute("data-bind-level");
            if (!isBlank(bindLevelAttr)) {
                style.bindLevel = bindLevelAttr.trim();
            }
            String bindAngleAttr = element.getAttribute("data-bind-angle");
            if (!isBlank(bindAngleAttr)) {
                style.bindAngle = bindAngleAttr.trim();
            }
            String bindOpacityAttr = element.getAttribute("data-bind-opacity");
            if (!isBlank(bindOpacityAttr)) {
                style.bindOpacity = bindOpacityAttr.trim();
            }

            String colorMapAttr = element.getAttribute("data-color-map");
            if (!isBlank(colorMapAttr)) {
                style.colorMap = parseValueMap(colorMapAttr);
            }
            String visibleMapAttr = element.getAttribute("data-visible-map");
            if (!isBlank(visibleMapAttr)) {
                style.visibleMap = parseValueMap(visibleMapAttr);
            }
            String textMapAttr = element.getAttribute("data-text-map");
            if (!isBlank(textMapAttr)) {
                style.textMap = parseValueMap(textMapAttr);
            }
            String statusMapAttr = element.getAttribute("data-status-map");
            if (!isBlank(statusMapAttr)) {
                style.statusMap = parseValueMap(statusMapAttr);
            }
            String angleMapAttr = element.getAttribute("data-angle-map");
            if (!isBlank(angleMapAttr)) {
                style.angleMap = parseValueMap(angleMapAttr);
            }
            String textFormatAttr = element.getAttribute("data-text-format");
            if (!isBlank(textFormatAttr)) {
                style.textFormat = textFormatAttr;
            }
            String rangeAttr = element.getAttribute("data-range");
            if (!isBlank(rangeAttr)) {
                double[] range = TransformParser.numbers(rangeAttr);
                if (range.length >= 2) {
                    style.rangeMin = Math.min(range[0], range[1]);
                    style.rangeMax = Math.max(range[0], range[1]);
                    style.rangeExplicit = true;
                }
            }
            String pointLabelAttr = element.getAttribute("data-point-label");
            if (!isBlank(pointLabelAttr)) {
                style.pointLabel = pointLabelAttr.trim();
            }
            String pointUnitAttr = element.getAttribute("data-point-unit");
            if (!isBlank(pointUnitAttr)) {
                style.pointUnit = pointUnitAttr.trim();
            }
            String pointTypeAttr = element.getAttribute("data-point-type");
            if (!isBlank(pointTypeAttr)) {
                style.pointType = pointTypeAttr.trim();
            }
            if (element.hasAttribute("data-default-value")) {
                style.pointDefault = parsePointValue(element.getAttribute("data-default-value"));
                style.pointDefaultExplicit = true;
            }
            return style;
        }

        private void applyRole(String role, org.w3c.dom.Element element) {
            this.role = role;
            if (!element.hasAttribute("data-depth")) {
                depth = defaultDepth(role);
            }
            if (!element.hasAttribute("data-elevation")) {
                elevation = defaultElevation(role);
                elevationExplicit = false;
            }
            if (!element.hasAttribute("data-material")) {
                material = materialForRole(role);
            }
        }

        private static Map<String, String> parseValueMap(String raw) {
            Map<String, String> result = new LinkedHashMap<>();
            if (raw == null) {
                return result;
            }
            for (String part : raw.split(";")) {
                int colon = part.indexOf(':');
                if (colon <= 0) {
                    continue;
                }
                String key = part.substring(0, colon).trim();
                String value = part.substring(colon + 1).trim();
                if (!key.isEmpty() && !value.isEmpty()) {
                    result.put(key, value);
                }
            }
            return result;
        }

        private static Object parsePointValue(String raw) {
            if (raw == null) {
                return "";
            }
            String value = raw.trim();
            if ("true".equalsIgnoreCase(value)) {
                return true;
            }
            if ("false".equalsIgnoreCase(value)) {
                return false;
            }
            try {
                return Double.parseDouble(value);
            } catch (NumberFormatException ignored) {
                return value;
            }
        }

        private static double parseDouble(String value, double fallback) {
            if (value == null) {
                return fallback;
            }
            try {
                return Double.parseDouble(value.trim().replace("px", ""));
            } catch (NumberFormatException ex) {
                return fallback;
            }
        }

        private static boolean parseBoolean(String value, boolean fallback) {
            if (value == null) {
                return fallback;
            }
            return switch (value.trim().toLowerCase(Locale.ROOT)) {
                case "true", "1", "yes", "on" -> true;
                case "false", "0", "no", "off" -> false;
                default -> fallback;
            };
        }
    }
}
