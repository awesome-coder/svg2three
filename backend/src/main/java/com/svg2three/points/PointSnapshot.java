package com.svg2three.points;

import java.util.Map;

/**
 * Atomic snapshot of all known points. Used by the REST endpoint and as the
 * first SSE event after a client connects.
 */
public record PointSnapshot(
        Map<String, PointValue> values,
        long sequence,
        long serverTime
) {
}
