package com.svg2three.svg;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses an SVG transform attribute into a single affine matrix.
 */
public final class TransformParser {

    private static final Pattern FUNCTION = Pattern.compile("(matrix|translate|scale|rotate|skewX|skewY)\\s*\\(([^)]*)\\)");
    private static final Pattern NUMBER = Pattern.compile("[-+]?(?:\\d*\\.\\d+|\\d+\\.?)(?:[eE][-+]?\\d+)?");

    private TransformParser() {
    }

    public static Transform2D parse(String value) {
        if (value == null || value.isBlank()) {
            return Transform2D.IDENTITY;
        }
        Transform2D result = Transform2D.IDENTITY;
        Matcher matcher = FUNCTION.matcher(value);
        while (matcher.find()) {
            String name = matcher.group(1);
            double[] p = numbers(matcher.group(2));
            Transform2D next = switch (name) {
                case "matrix" -> p.length >= 6
                        ? new Transform2D(p[0], p[1], p[2], p[3], p[4], p[5])
                        : Transform2D.IDENTITY;
                case "translate" -> new Transform2D(1, 0, 0, 1,
                        p.length > 0 ? p[0] : 0,
                        p.length > 1 ? p[1] : 0);
                case "scale" -> new Transform2D(
                        p.length > 0 ? p[0] : 1, 0, 0,
                        p.length > 1 ? p[1] : (p.length > 0 ? p[0] : 1),
                        0, 0);
                case "rotate" -> rotation(p);
                case "skewX" -> new Transform2D(1, 0, Math.tan(Math.toRadians(p.length > 0 ? p[0] : 0)), 1, 0, 0);
                case "skewY" -> new Transform2D(1, Math.tan(Math.toRadians(p.length > 0 ? p[0] : 0)), 0, 1, 0, 0);
                default -> Transform2D.IDENTITY;
            };
            // SVG applies the functions in listed order to the coordinate system.
            result = result.multiply(next);
        }
        return result;
    }

    private static Transform2D rotation(double[] p) {
        double angle = Math.toRadians(p.length > 0 ? p[0] : 0);
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        Transform2D rotate = new Transform2D(cos, sin, -sin, cos, 0, 0);
        if (p.length >= 3) {
            double cx = p[1];
            double cy = p[2];
            Transform2D toOrigin = new Transform2D(1, 0, 0, 1, -cx, -cy);
            Transform2D back = new Transform2D(1, 0, 0, 1, cx, cy);
            return back.multiply(rotate).multiply(toOrigin);
        }
        return rotate;
    }

    public static double[] numbers(String text) {
        List<Double> values = new ArrayList<>();
        Matcher m = NUMBER.matcher(text);
        while (m.find()) {
            try {
                values.add(Double.parseDouble(m.group()));
            } catch (NumberFormatException ignored) {
                // Ignore malformed numbers; the caller falls back to defaults.
            }
        }
        double[] array = new double[values.size()];
        for (int i = 0; i < values.size(); i++) {
            array[i] = values.get(i);
        }
        return array;
    }
}
