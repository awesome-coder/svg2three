package com.svg2three.points;

import com.svg2three.scene.model.SceneDocument;
import com.svg2three.svg.SvgParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PointServiceTest {

    private PointService pointService;

    @AfterEach
    void tearDown() {
        if (pointService != null) {
            pointService.shutdown();
        }
    }

    @Test
    void registersScenePointsAndWritesValues() {
        SceneDocument scene = SvgParser.parse("""
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" fill="none">
                  <g data-layer="pump" data-role="device" data-depth="1" data-elevation="0"
                     data-bind-spin="P101_RUN" data-default-value="true"
                     data-point-label="P-101 运行" data-point-type="boolean">
                    <rect x="10" y="10" width="80" height="80" fill="#456"/>
                  </g>
                </svg>
                """, "scene", "test");

        pointService = new PointService();
        pointService.registerScene(scene);

        PointSnapshot initial = pointService.snapshot();
        assertThat(initial.values()).containsKey("P101_RUN");
        assertThat(initial.values().get("P101_RUN").value()).isEqualTo(true);
        assertThat(pointService.list()).hasSize(1);
        assertThat(pointService.list().get(0).label()).isEqualTo("P-101 运行");

        pointService.write(Map.of("P101_RUN", false), "GOOD", "scada");
        PointValue updated = pointService.get("P101_RUN");
        assertThat(updated.value()).isEqualTo(false);
        assertThat(updated.source()).isEqualTo("scada");
    }

    @Test
    void acceptsUnknownTagsFromExternalGateway() {
        pointService = new PointService();
        pointService.writeOne("EXTERNAL_TAG", 42.5, "GOOD", "gateway");

        assertThat(pointService.snapshot().values().get("EXTERNAL_TAG").value()).isEqualTo(42.5);
        assertThat(pointService.list()).anySatisfy(view -> {
            assertThat(view.tag()).isEqualTo("EXTERNAL_TAG");
            assertThat(view.type()).isEqualTo("number");
        });
    }
}
