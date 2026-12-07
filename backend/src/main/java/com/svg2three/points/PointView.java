package com.svg2three.points;

import java.util.List;

/**
 * API view that combines point metadata discovered from SVG bindings with the
 * current runtime value.
 */
public record PointView(
        String tag,
        String label,
        String type,
        String unit,
        Object defaultValue,
        Double min,
        Double max,
        List<String> states,
        Object value,
        String quality,
        long timestamp,
        String source
) {
}
