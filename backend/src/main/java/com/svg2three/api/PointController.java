package com.svg2three.api;

import com.svg2three.points.PointService;
import com.svg2three.points.PointSnapshot;
import com.svg2three.points.PointValue;
import com.svg2three.points.PointView;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

/**
 * Public point-value integration API.
 *
 * External systems can write with POST /api/points/values or
 * PUT /api/points/{tag}; browsers and other consumers subscribe to
 * GET /api/points/stream (Server-Sent Events).
 */
@RestController
@RequestMapping("/api/points")
public class PointController {

    private final PointService pointService;

    public PointController(PointService pointService) {
        this.pointService = pointService;
    }

    @GetMapping
    public List<PointView> points() {
        return pointService.list();
    }

    @GetMapping("/values")
    public PointSnapshot snapshot() {
        return pointService.snapshot();
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        return pointService.subscribe();
    }

    @GetMapping("/{tag}")
    public PointValue point(@PathVariable String tag) {
        return pointService.get(tag);
    }

    @PutMapping("/{tag}")
    public PointSnapshot writeOne(@PathVariable String tag, @RequestBody PointWriteRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return pointService.writeOne(tag, request.value(), request.quality(), request.source());
    }

    @PostMapping("/values")
    public PointSnapshot writeBatch(@RequestBody PointBatchWriteRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return pointService.write(request.values(), request.quality(), request.source());
    }

    public record PointWriteRequest(Object value, String quality, String source) {
    }

    public record PointBatchWriteRequest(Map<String, Object> values, String quality, String source) {
    }
}
