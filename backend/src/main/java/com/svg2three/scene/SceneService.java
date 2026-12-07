package com.svg2three.scene;

import com.svg2three.points.PointService;
import com.svg2three.scene.model.SceneDocument;
import com.svg2three.svg.SvgParser;
import org.springframework.stereotype.Service;

/**
 * Entry point for the SVG → scene compilation pipeline.
 */
@Service
public class SceneService {

    private static final int MAX_SVG_LENGTH = 2_000_000;

    private final PointService pointService;

    public SceneService(PointService pointService) {
        this.pointService = pointService;
    }

    public SceneDocument compile(String svg, String name, String description) {
        if (svg == null || svg.isBlank()) {
            throw new IllegalArgumentException("请提供 SVG 内容");
        }
        if (svg.length() > MAX_SVG_LENGTH) {
            throw new IllegalArgumentException("SVG 超过 2MB 限制");
        }
        SceneDocument scene = SvgParser.parse(svg, safeName(name), description);
        pointService.registerScene(scene);
        return scene;
    }

    private String safeName(String name) {
        if (name == null || name.isBlank()) {
            return "未命名工业场景";
        }
        String trimmed = name.trim();
        return trimmed.length() > 60 ? trimmed.substring(0, 60) : trimmed;
    }
}
