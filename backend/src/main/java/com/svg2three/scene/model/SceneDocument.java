package com.svg2three.scene.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Map;

/**
 * The complete 3D scene description produced by the backend.
 * All coordinates are already normalised to a centre-origin, Y-up scene space.
 */
public record SceneDocument(
        String id,
        String name,
        String description,
        String generatedAt,
        Viewport viewport,
        List<Layer> layers,
        Stats stats,
        List<String> warnings,
        List<PointSpec> points,
        long parseTimeMs
) {

    public record Viewport(
            double width,
            double height,
            double svgWidth,
            double svgHeight,
            double scale,
            double minX,
            double maxX,
            double minY,
            double maxY
    ) {
    }

    public record Layer(
            String id,
            String name,
            String role,
            String color,
            String material,
            int shapeCount,
            List<Element> elements
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Element(
            String id,
            String name,
            String type,          // solid | stroke | label
            List<Solid> solids,   // type == solid
            List<Point> points,   // type == stroke
            String text,          // type == label
            Double fontSize,
            String align,
            double depth,
            double elevation,
            String color,
            String topColor,
            String material,
            double opacity,
            double strokeWidth,
            boolean closed,
            boolean flow,
            boolean spin,
            String status,
            String role,
            Map<String, Binding> bindings
    ) {
        public static Element labelled(String id, String name, String text, double x, double y,
                                       double fontSize, String align, double elevation,
                                       String color, String role, String status,
                                       Map<String, Binding> bindings) {
            return new Element(id, name, "label", null, List.of(new Point(x, y)), text,
                    fontSize, align, 0.0, elevation, color, color, "label", 1.0, 0.0,
                    false, false, false, status, role,
                    bindings == null ? Map.of() : bindings);
        }
    }

    /**
     * A point-driven property. The map key in Element.bindings identifies the
     * target property: color, visible, text, status, spin, flow, level, angle, opacity.
     */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Binding(
            String tag,
            String format,
            Map<String, String> valueMap,
            Double min,
            Double max
    ) {
    }

    /**
     * Metadata discovered from the SVG. The current value lives in the point
     * service and is streamed separately, so scene compilation stays stateless.
     */
    public record PointSpec(
            String tag,
            String label,
            String type,
            String unit,
            Object defaultValue,
            Double min,
            Double max,
            List<String> states
    ) {
    }

    public record Solid(List<Point> outer, List<List<Point>> holes) {
    }

    public record Point(double x, double y) {
    }

    public record Stats(
            int layers,
            int solids,
            int strokes,
            int labels,
            int totalElements,
            int devices,
            int pipes,
            int valves,
            int bindings
    ) {
    }
}
