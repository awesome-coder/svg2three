package com.svg2three.api;

import jakarta.validation.constraints.Size;

/**
 * Request payload for POST /api/scene.
 */
public record SceneRequest(
        @Size(max = 2_000_000, message = "SVG 超过 2MB 限制")
        String svg,
        @Size(max = 60, message = "名称最多 60 个字符")
        String name,
        @Size(max = 300, message = "描述最多 300 个字符")
        String description
) {
}
