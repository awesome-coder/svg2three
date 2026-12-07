package com.svg2three.svg;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Small colour utility tailored to SVG presentation attributes. It handles
 * hex, rgb(a), hsl(a) and the named colours that appear in industrial HMI
 * drawings, plus a soft lighten used for the top faces of extrusions.
 */
public final class ColorSupport {

    public record Rgba(int r, int g, int b, double a) {
        public String hex() {
            return String.format(Locale.ROOT, "#%02x%02x%02x", clamp(r), clamp(g), clamp(b));
        }
    }

    private static final Pattern RGB = Pattern.compile(
            "rgba?\\(\\s*([\\d.]+)\\s*[,\\s]\\s*([\\d.]+)\\s*[,\\s]\\s*([\\d.]+)\\s*(?:[,/]\\s*([\\d.]+)\\s*)?\\)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HSL = Pattern.compile(
            "hsla?\\(\\s*([\\d.]+)(?:deg)?\\s*[,\\s]\\s*([\\d.]+)%\\s*[,\\s]\\s*([\\d.]+)%\\s*(?:[,/]\\s*([\\d.]+)\\s*)?\\)",
            Pattern.CASE_INSENSITIVE);

    private static final Map<String, String> NAMED = new HashMap<>();

    static {
        NAMED.put("aliceblue", "#f0f8ff");
        NAMED.put("aqua", "#00ffff");
        NAMED.put("aquamarine", "#7fffd4");
        NAMED.put("black", "#000000");
        NAMED.put("blue", "#0000ff");
        NAMED.put("brown", "#a52a2a");
        NAMED.put("coral", "#ff7f50");
        NAMED.put("crimson", "#dc143c");
        NAMED.put("cyan", "#00ffff");
        NAMED.put("darkblue", "#00008b");
        NAMED.put("darkgray", "#a9a9a9");
        NAMED.put("darkgrey", "#a9a9a9");
        NAMED.put("darkorange", "#ff8c00");
        NAMED.put("darkred", "#8b0000");
        NAMED.put("dimgray", "#696969");
        NAMED.put("dimgrey", "#696969");
        NAMED.put("forestgreen", "#228b22");
        NAMED.put("gold", "#ffd700");
        NAMED.put("goldenrod", "#daa520");
        NAMED.put("gray", "#808080");
        NAMED.put("green", "#008000");
        NAMED.put("grey", "#808080");
        NAMED.put("indigo", "#4b0082");
        NAMED.put("lightblue", "#add8e6");
        NAMED.put("lightgray", "#d3d3d3");
        NAMED.put("lightgrey", "#d3d3d3");
        NAMED.put("lime", "#00ff00");
        NAMED.put("limegreen", "#32cd32");
        NAMED.put("magenta", "#ff00ff");
        NAMED.put("maroon", "#800000");
        NAMED.put("navy", "#000080");
        NAMED.put("olive", "#808000");
        NAMED.put("orange", "#ffa500");
        NAMED.put("orangered", "#ff4500");
        NAMED.put("orchid", "#da70d6");
        NAMED.put("pink", "#ffc0cb");
        NAMED.put("purple", "#800080");
        NAMED.put("red", "#ff0000");
        NAMED.put("royalblue", "#4169e1");
        NAMED.put("salmon", "#fa8072");
        NAMED.put("seagreen", "#2e8b57");
        NAMED.put("silver", "#c0c0c0");
        NAMED.put("skyblue", "#87ceeb");
        NAMED.put("slategray", "#708090");
        NAMED.put("slategrey", "#708090");
        NAMED.put("steelblue", "#4682b4");
        NAMED.put("teal", "#008080");
        NAMED.put("tomato", "#ff6347");
        NAMED.put("turquoise", "#40e0d0");
        NAMED.put("violet", "#ee82ee");
        NAMED.put("white", "#ffffff");
        NAMED.put("whitesmoke", "#f5f5f5");
        NAMED.put("yellow", "#ffff00");
        NAMED.put("yellowgreen", "#9acd32");
        NAMED.put("transparent", "#00000000");
    }

    private ColorSupport() {
    }

    public static Rgba parse(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty() || "none".equalsIgnoreCase(value) || "inherit".equalsIgnoreCase(value)) {
            return null;
        }
        if (value.startsWith("#")) {
            return parseHex(value);
        }
        if (value.regionMatches(true, 0, "rgb", 0, 3)) {
            Matcher matcher = RGB.matcher(value);
            if (matcher.find()) {
                return new Rgba((int) parseDouble(matcher.group(1)), (int) parseDouble(matcher.group(2)),
                        (int) parseDouble(matcher.group(3)),
                        matcher.group(4) == null ? 1 : clampAlpha(parseDouble(matcher.group(4))));
            }
        }
        if (value.regionMatches(true, 0, "hsl", 0, 3)) {
            Matcher matcher = HSL.matcher(value);
            if (matcher.find()) {
                Rgba rgb = hslToRgb(parseDouble(matcher.group(1)), parseDouble(matcher.group(2)) / 100,
                        parseDouble(matcher.group(3)) / 100);
                double alpha = matcher.group(4) == null ? 1 : clampAlpha(parseDouble(matcher.group(4)));
                return new Rgba(rgb.r(), rgb.g(), rgb.b(), alpha);
            }
        }
        String named = NAMED.get(value.toLowerCase(Locale.ROOT));
        if (named != null) {
            return parseHex(named);
        }
        return null;
    }

    public static String lighten(String hex, double amount) {
        Rgba rgba = parse(hex);
        if (rgba == null) {
            return hex;
        }
        int r = (int) Math.round(rgba.r() + (255 - rgba.r()) * amount);
        int g = (int) Math.round(rgba.g() + (255 - rgba.g()) * amount);
        int b = (int) Math.round(rgba.b() + (255 - rgba.b()) * amount);
        return new Rgba(r, g, b, rgba.a()).hex();
    }

    public static String darken(String hex, double amount) {
        Rgba rgba = parse(hex);
        if (rgba == null) {
            return hex;
        }
        int r = (int) Math.round(rgba.r() * (1 - amount));
        int g = (int) Math.round(rgba.g() * (1 - amount));
        int b = (int) Math.round(rgba.b() * (1 - amount));
        return new Rgba(r, g, b, rgba.a()).hex();
    }

    public static String withAlpha(String hex, double alpha) {
        Rgba rgba = parse(hex);
        if (rgba == null) {
            return hex;
        }
        return String.format(Locale.ROOT, "rgba(%d,%d,%d,%.3f)",
                rgba.r(), rgba.g(), rgba.b(), clampAlpha(alpha));
    }

    private static Rgba parseHex(String value) {
        String hex = value.substring(1);
        if (hex.length() == 3) {
            hex = "" + hex.charAt(0) + hex.charAt(0)
                    + hex.charAt(1) + hex.charAt(1)
                    + hex.charAt(2) + hex.charAt(2);
        } else if (hex.length() == 4) {
            hex = "" + hex.charAt(0) + hex.charAt(0)
                    + hex.charAt(1) + hex.charAt(1)
                    + hex.charAt(2) + hex.charAt(2)
                    + hex.charAt(3) + hex.charAt(3);
        }
        try {
            if (hex.length() == 6) {
                return new Rgba(Integer.parseInt(hex.substring(0, 2), 16),
                        Integer.parseInt(hex.substring(2, 4), 16),
                        Integer.parseInt(hex.substring(4, 6), 16), 1);
            }
            if (hex.length() == 8) {
                return new Rgba(Integer.parseInt(hex.substring(0, 2), 16),
                        Integer.parseInt(hex.substring(2, 4), 16),
                        Integer.parseInt(hex.substring(4, 6), 16),
                        Integer.parseInt(hex.substring(6, 8), 16) / 255.0);
            }
        } catch (NumberFormatException ignored) {
            return null;
        }
        return null;
    }

    private static Rgba hslToRgb(double h, double s, double l) {
        double hue = ((h % 360) + 360) % 360 / 360;
        if (s == 0) {
            int v = (int) Math.round(l * 255);
            return new Rgba(v, v, v, 1);
        }
        double q = l < 0.5 ? l * (1 + s) : l + s - l * s;
        double p = 2 * l - q;
        return new Rgba((int) Math.round(hueToRgb(p, q, hue + 1.0 / 3) * 255),
                (int) Math.round(hueToRgb(p, q, hue) * 255),
                (int) Math.round(hueToRgb(p, q, hue - 1.0 / 3) * 255), 1);
    }

    private static double hueToRgb(double p, double q, double t) {
        if (t < 0) {
            t += 1;
        }
        if (t > 1) {
            t -= 1;
        }
        if (t < 1.0 / 6) {
            return p + (q - p) * 6 * t;
        }
        if (t < 0.5) {
            return q;
        }
        if (t < 2.0 / 3) {
            return p + (q - p) * (2.0 / 3 - t) * 6;
        }
        return p;
    }

    private static double parseDouble(String value) {
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private static double clampAlpha(double value) {
        return Math.max(0, Math.min(1, value));
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
