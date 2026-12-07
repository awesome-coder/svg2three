package com.svg2three.points;

/**
 * One point change pushed to SSE subscribers.
 */
public record PointUpdate(
        String tag,
        Object value,
        String quality,
        String unit,
        long timestamp,
        String source,
        long sequence
) {
}
