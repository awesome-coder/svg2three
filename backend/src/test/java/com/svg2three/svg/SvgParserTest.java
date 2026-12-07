package com.svg2three.svg;

import com.svg2three.scene.model.SceneDocument;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SvgParserTest {

    private static final String SCENE = """
            <svg xmlns="http://www.w3.org/2000/svg" width="200" height="100" viewBox="0 0 200 100" fill="none">
              <title>测试工业场景</title>
              <g data-layer="base" data-role="base" data-depth="0.5" data-elevation="0">
                <rect x="10" y="10" width="80" height="60" fill="#334455"/>
              </g>
              <g data-layer="device" data-role="device" data-depth="2" data-elevation="0.5" transform="translate(100 50)">
                <circle cx="0" cy="0" r="20" fill="#8899aa"/>
                <g data-role="detail" data-depth="0.2" data-elevation="2.8" data-spin="true">
                  <path d="M-5 -5 L5 -5 L5 5 L-5 5 Z" fill="#ffffff"/>
                </g>
              </g>
              <g data-layer="pipes" data-role="pipe" data-elevation="1.5" data-flow="true">
                <path d="M20 90 H180" fill="none" stroke="#88aacc" stroke-width="10"/>
              </g>
              <g data-layer="labels" data-role="part" data-elevation="4">
                <text x="100" y="20" font-size="20" fill="#ddeeff" text-anchor="middle">PUMP</text>
                <text x="100" y="40" font-size="20" fill="#ddeeff" data-label="false">HIDDEN</text>
              </g>
            </svg>
            """;

    @Test
    void extractsLayersGeometryAndIndustrialMetadata() {
        SceneDocument scene = SvgParser.parse(SCENE, "fallback", "description");

        assertThat(scene.name()).isEqualTo("测试工业场景");
        assertThat(scene.layers()).hasSize(4);
        assertThat(scene.stats().layers()).isEqualTo(4);
        assertThat(scene.stats().solids()).isEqualTo(3);
        assertThat(scene.stats().strokes()).isEqualTo(1);
        assertThat(scene.stats().labels()).isEqualTo(1);
        assertThat(scene.stats().devices()).isEqualTo(1);
        assertThat(scene.stats().pipes()).isEqualTo(1);
        assertThat(scene.warnings()).isEmpty();

        SceneDocument.Element base = scene.layers().get(0).elements().get(0);
        assertThat(base.type()).isEqualTo("solid");
        assertThat(base.elevation()).isZero();
        assertThat(base.depth()).isEqualTo(0.5);
        // viewBox is normalised to a 30-unit maximum dimension, origin at the centre.
        assertThat(base.solids().get(0).outer().get(0).x()).isEqualTo(-13.5);
        assertThat(base.solids().get(0).outer().get(0).y()).isEqualTo(6.0);

        SceneDocument.Element pipe = scene.layers().get(2).elements().get(0);
        assertThat(pipe.type()).isEqualTo("stroke");
        assertThat(pipe.flow()).isTrue();
        assertThat(pipe.elevation()).isEqualTo(1.55);
        assertThat(pipe.strokeWidth()).isGreaterThan(0);

        SceneDocument.Element label = scene.layers().get(3).elements().get(0);
        assertThat(label.type()).isEqualTo("label");
        assertThat(label.text()).isEqualTo("PUMP");
        assertThat(label.points().get(0).x()).isEqualTo(0.0);
        assertThat(scene.layers().get(3).elements()).hasSize(1);
    }

    @Test
    void supportsHolesAndSpinMetadata() {
        String svg = """
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 200" fill="none">
                  <g data-layer="ring" data-role="device" data-depth="2" data-elevation="1">
                    <path d="M100 20 A80 80 0 1 0 100 180 A80 80 0 1 0 100 20 Z
                             M100 50 A50 50 0 1 0 100 150 A50 50 0 1 0 100 50 Z" fill="#557788"/>
                  </g>
                  <g data-layer="rotor" data-role="detail" data-spin="true" data-elevation="3.2">
                    <circle cx="100" cy="100" r="20" fill="#bbccdd"/>
                  </g>
                </svg>
                """;

        SceneDocument scene = SvgParser.parse(svg, "ring", "test");
        SceneDocument.Element ring = scene.layers().get(0).elements().get(0);
        assertThat(ring.solids()).hasSize(1);
        assertThat(ring.solids().get(0).holes()).hasSize(1);
        assertThat(scene.layers().get(1).elements().get(0).spin()).isTrue();
        assertThat(scene.stats().devices()).isEqualTo(1);
    }

    @Test
    void rejectsMalformedSvg() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> SvgParser.parse("<svg><", "bad", "bad"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SVG 解析失败");
    }

    @Test
    void extractsPointBindingsAndPointMetadata() {
        String svg = """
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 100" fill="none">
                  <g data-layer="pump" data-role="device" data-depth="1" data-elevation="0"
                     data-bind-color="P101_STATUS"
                     data-color-map="running:#57e0c6;stopped:#586b78"
                     data-default-value="running"
                     data-point-label="P-101 状态" data-point-type="string">
                    <circle cx="100" cy="50" r="30" fill="#557788"/>
                  </g>
                  <g data-layer="rotor" data-role="detail" data-depth="0.4" data-elevation="2"
                     data-bind-spin="P101_RUN" data-default-value="true"
                     data-point-label="P-101 运行" data-point-type="boolean">
                    <rect x="80" y="30" width="40" height="40" fill="#8899aa"/>
                  </g>
                  <g data-layer="level" data-role="glow" data-depth="2" data-elevation="2">
                    <rect x="20" y="20" width="20" height="20" fill="#57e0c6"
                          data-bind-level="T201_LEVEL" data-range="0,100" data-default-value="68"
                          data-bind-text="T201_LEVEL" data-text-format="液位 {value}%"
                          data-point-label="T-201 液位" data-point-unit="%" data-point-type="number"/>
                  </g>
                </svg>
                """;

        SceneDocument scene = SvgParser.parse(svg, "bindings", "test");
        SceneDocument.Element pump = scene.layers().get(0).elements().get(0);
        assertThat(pump.bindings()).containsKey("color");
        assertThat(pump.bindings().get("color").tag()).isEqualTo("P101_STATUS");
        assertThat(pump.bindings().get("color").valueMap())
                .containsEntry("running", "#57e0c6")
                .containsEntry("stopped", "#586b78");

        SceneDocument.PointSpec status = scene.points().stream()
                .filter(spec -> "P101_STATUS".equals(spec.tag()))
                .findFirst().orElseThrow();
        assertThat(status.label()).isEqualTo("P-101 状态");
        assertThat(status.type()).isEqualTo("string");
        assertThat(status.defaultValue()).isEqualTo("running");
        assertThat(status.states()).contains("running", "stopped");

        SceneDocument.Element rotor = scene.layers().get(1).elements().get(0);
        assertThat(rotor.bindings().get("spin").tag()).isEqualTo("P101_RUN");
        SceneDocument.PointSpec runSpec = scene.points().stream()
                .filter(spec -> "P101_RUN".equals(spec.tag()))
                .findFirst().orElseThrow();
        assertThat(runSpec.type()).isEqualTo("boolean");
        assertThat(runSpec.defaultValue()).isEqualTo(true);

        SceneDocument.Element level = scene.layers().get(2).elements().get(0);
        assertThat(level.bindings().get("level").tag()).isEqualTo("T201_LEVEL");
        assertThat(level.bindings().get("level").min()).isEqualTo(0.0);
        assertThat(level.bindings().get("level").max()).isEqualTo(100.0);
        assertThat(level.bindings().get("text").format()).isEqualTo("液位 {value}%");

        SceneDocument.PointSpec levelSpec = scene.points().stream()
                .filter(spec -> "T201_LEVEL".equals(spec.tag()))
                .findFirst().orElseThrow();
        assertThat(levelSpec.type()).isEqualTo("number");
        assertThat(levelSpec.defaultValue()).isEqualTo(68.0);
        assertThat(levelSpec.unit()).isEqualTo("%");
        assertThat(scene.stats().bindings()).isGreaterThanOrEqualTo(4);
    }
}
