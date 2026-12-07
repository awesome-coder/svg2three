package com.svg2three.svg;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PathDataParserTest {

    @Test
    void parsesAbsoluteAndRelativeLineCommands() {
        List<List<double[]>> subpaths = PathDataParser.parse("M10 20 h30 v15 H20 Z");

        assertThat(subpaths).hasSize(1);
        List<double[]> points = subpaths.get(0);
        assertThat(points).hasSize(5);
        assertThat(points.get(0)).containsExactly(10, 20);
        assertThat(points.get(1)).containsExactly(40, 20);
        assertThat(points.get(2)).containsExactly(40, 35);
        assertThat(points.get(3)).containsExactly(20, 35);
        assertThat(points.get(4)).containsExactly(10, 20);
    }

    @Test
    void handlesMultipleSubpathsAndImplicitLineAfterMove() {
        List<List<double[]>> subpaths = PathDataParser.parse("M0 0 10 0 10 10 Z M20 20 L30 30");

        assertThat(subpaths).hasSize(2);
        assertThat(subpaths.get(0)).hasSize(4);
        assertThat(subpaths.get(1)).hasSize(2);
        assertThat(subpaths.get(1).get(1)).containsExactly(30, 30);
    }

    @Test
    void flattensCubicQuadraticAndSmoothCurves() {
        List<double[]> cubic = PathDataParser.parse("M0 0 C 0 50, 50 50, 50 0").get(0);
        assertThat(cubic.size()).isGreaterThan(10);
        assertThat(cubic.get(cubic.size() - 1)).containsExactly(50, 0);

        List<double[]> smooth = PathDataParser.parse("M0 0 C 10 20, 30 20, 40 0 S 70 -20, 80 0").get(0);
        assertThat(smooth.size()).isGreaterThan(20);
        assertThat(smooth.get(smooth.size() - 1)).containsExactly(80, 0);

        List<double[]> quadratic = PathDataParser.parse("M0 0 Q 25 50 50 0 T 100 0").get(0);
        assertThat(quadratic.size()).isGreaterThan(15);
        assertThat(quadratic.get(quadratic.size() - 1)).containsExactly(100, 0);
    }

    @Test
    void convertsArcsToPolylineEndingAtEndpoint() {
        List<double[]> arc = PathDataParser.parse("M10 50 A40 40 0 1 0 90 50").get(0);

        assertThat(arc.size()).isGreaterThan(10);
        assertThat(arc.get(arc.size() - 1)[0]).isCloseTo(90, within(1e-6));
        assertThat(arc.get(arc.size() - 1)[1]).isCloseTo(50, within(1e-6));
        // The arc must bulge one full radius away from the chord on one side.
        double minY = arc.stream().mapToDouble(point -> point[1]).min().orElse(100);
        double maxY = arc.stream().mapToDouble(point -> point[1]).max().orElse(0);
        assertThat(minY < 20 || maxY > 80).isTrue();
    }

    @Test
    void rejectsUnknownCommands() {
        assertThatThrownBy(() -> PathDataParser.parse("M0 0 X10 10"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported path command");
    }

    private static org.assertj.core.data.Offset<Double> within(double value) {
        return org.assertj.core.data.Offset.offset(value);
    }
}
