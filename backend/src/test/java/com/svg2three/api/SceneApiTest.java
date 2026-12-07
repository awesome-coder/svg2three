package com.svg2three.api;

import com.svg2three.points.PointSnapshot;
import com.svg2three.scene.model.SceneDocument;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SceneApiTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void listsSamplesAndCompilesBuiltInScene() {
        ResponseEntity<List> samples = restTemplate.getForEntity("/api/samples", List.class);
        assertThat(samples.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(samples.getBody()).hasSize(4);

        ResponseEntity<SceneDocument> scene = restTemplate.postForEntity(
                "/api/scene/sample/pump-skid", null, SceneDocument.class);
        assertThat(scene.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(scene.getBody()).isNotNull();
        assertThat(scene.getBody().stats().totalElements()).isGreaterThan(50);
        assertThat(scene.getBody().layers()).isNotEmpty();
    }

    @Test
    void compilesCustomSvgPostedByTheEditor() {
        String svg = """
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" fill="none">
                  <g data-layer="panel" data-role="panel"><rect x="10" y="10" width="80" height="80" fill="#456"/></g>
                </svg>
                """;
        ResponseEntity<SceneDocument> scene = restTemplate.postForEntity(
                "/api/scene", Map.of("svg", svg, "name", "编辑器场景"), SceneDocument.class);

        assertThat(scene.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(scene.getBody().name()).isEqualTo("编辑器场景");
        assertThat(scene.getBody().stats().solids()).isEqualTo(1);
    }

    @Test
    void rejectsInvalidSvgWithReadableChineseError() {
        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/scene", Map.of("svg", "<svg><broken"), Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().get("error")).isEqualTo("invalid_svg");
        assertThat(String.valueOf(response.getBody().get("message"))).contains("SVG 解析失败");
    }

    @Test
    void exposesPointApiAndAppliesExternalWrites() {
        String svg = """
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" fill="none">
                  <g data-layer="pump" data-role="device" data-depth="1" data-elevation="0"
                     data-bind-spin="TEST_RUN" data-default-value="true"
                     data-point-label="测试运行" data-point-type="boolean">
                    <rect x="20" y="20" width="60" height="60" fill="#456"/>
                  </g>
                </svg>
                """;
        restTemplate.postForEntity("/api/scene",
                Map.of("svg", svg, "name", "点值测试场景"), SceneDocument.class);

        ResponseEntity<List> pointList = restTemplate.getForEntity("/api/points", List.class);
        assertThat(pointList.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(pointList.getBody()).anySatisfy(item -> {
            Map<?, ?> view = (Map<?, ?>) item;
            assertThat(view.get("tag")).isEqualTo("TEST_RUN");
        });

        ResponseEntity<PointSnapshot> write = restTemplate.exchange(
                "/api/points/TEST_RUN",
                HttpMethod.PUT,
                new HttpEntity<>(Map.of("value", false, "quality", "GOOD", "source", "scada")),
                PointSnapshot.class
        );
        assertThat(write.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(write.getBody()).isNotNull();
        assertThat(write.getBody().values().get("TEST_RUN").value()).isEqualTo(false);
        assertThat(write.getBody().values().get("TEST_RUN").source()).isEqualTo("scada");
    }
}
