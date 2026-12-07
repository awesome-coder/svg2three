package com.svg2three.points;

/**
 * Current value of an industrial point/tag.
 */
public record PointValue(
        String tag,
        Object value,
        String quality,
        String unit,
        long timestamp,
        String source
) {
}
