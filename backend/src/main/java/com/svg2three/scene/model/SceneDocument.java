package com.svg2three.scene.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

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
            String role
    ) {
        public static Element labelled(String id, String name, String text, double x, double y,
                                       double fontSize, String align, double elevation,
                                       String color, String role, String status) {
            return new Element(id, name, "label", null, List.of(new Point(x, y)), text,
                    fontSize, align, 0.0, elevation, color, color, "label", 1.0, 0.0,
                    false, false, false, status, role);
        }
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
            int valves
    ) {
    }
}
